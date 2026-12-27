import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import cv2
import numpy as np
import torch

sys.path.insert(0, str(Path(__file__).parent.parent))

import trained_corners as tc  # noqa: E402

# A card 200 px wide in a 2000 x 1500 photo, turned and seen in perspective.
CARD = np.array([[900.0, 640], [1095, 690], [1030, 960], [815, 905]])


class Views(unittest.TestCase):
    def test_the_center_of_the_view_is_the_point_asked_for(self):
        for angle in (0, 30, 180):
            m = tc.view_matrix((900, 640), 1000, angle, 256)
            np.testing.assert_allclose(tc.move([[900, 640]], m), [[127.5, 127.5]])

    def test_a_view_holds_its_side_of_the_photo(self):
        m = tc.view_matrix((1000, 750), 1024, 0, 256)
        np.testing.assert_allclose(tc.move([[1000, 750], [1400, 750]], m) @ [1, 0], [127.5, 227.5])

    def test_corners_come_back_from_the_view(self):
        m = tc.view_matrix((900, 640), 700, 37, 512)
        np.testing.assert_allclose(tc.move(tc.move(CARD, m), tc.back(m)), CARD, atol=1e-6)

    def test_the_picture_moves_with_its_corners(self):
        photo = np.zeros((1500, 2000, 3), np.uint8)
        x, y = 1200, 500
        cv2.circle(photo, (x, y), 12, (255, 255, 255), -1)
        for side, angle in ((2000, 0), (1700, 50), (400, -20)):
            view, m = tc.look(photo, (1150, 520), side, angle, 256)
            ys, xs = np.nonzero(view[..., 0] > 127)
            np.testing.assert_allclose([xs.mean(), ys.mean()], tc.move([[x, y]], m)[0], atol=0.3)

    def test_a_close_up_holds_the_whole_card_at_any_angle(self):
        center, side = tc.close_up(CARD)
        for angle in range(0, 360, 15):
            c = tc.move(CARD, tc.view_matrix(center, side, angle, 100))
            self.assertTrue(((c > 5) & (c < 95)).all())


class CornerMaps(unittest.TestCase):
    def test_a_corner_is_read_back_between_the_cells(self):
        corners = np.array([[[20.0, 33.3], [90.7, 41.2], [101.9, 110.4], [30.1, 99.6]]], np.float32)
        maps = tc.target_maps(torch.from_numpy(corners), 32)
        np.testing.assert_allclose(maps.sum((2, 3)), 1, atol=1e-5)
        np.testing.assert_allclose(tc.read_maps(maps.log().numpy()[0]), corners[0], atol=0.3)

    def test_the_loss_takes_a_card_and_the_same_card_upside_down_as_equals(self):
        corners = torch.tensor([[[20.0, 30], [90, 40], [100, 110], [30, 100]]])
        upside_down, sideways = corners.roll(2, 1), corners.roll(1, 1)
        scores = tc.target_maps(corners, 32).clamp_min(1e-9).log()
        right = tc.loss(scores, corners).item()
        self.assertAlmostEqual(tc.loss(scores, upside_down).item(), right, places=4)
        self.assertGreater(tc.loss(scores, sideways).item(), right + 1)


class Find(unittest.TestCase):
    """The way from a photo to 4 corners, with a stand-in for the network that knows the corners."""

    def setUp(self):
        self.photo = np.zeros((1500, 2000, 3), np.uint8)
        self.seen = []

    def network(self, answers):
        """Answers each look in turn with the given corners of the photo."""
        side, center = 2000, (999.5, 749.5)
        looks = [tc.view_matrix(center, side, 0, 256), tc.view_matrix(*tc.close_up(answers[0]), 0, 256)]

        def scores(view):
            self.seen.append(view.shape)
            i = len(self.seen) - 1
            corners = torch.from_numpy(tc.move(answers[i], looks[i])[None].astype(np.float32))
            return tc.target_maps(corners, 64).clamp_min(1e-9).log().numpy()[0]

        return scores

    def test_the_second_look_decides(self):
        rough = CARD + 15
        found = tc.find(self.network([rough, CARD]), self.photo, 256)
        self.assertEqual(self.seen, [(256, 256, 3)] * 2)
        np.testing.assert_allclose(found, CARD, atol=1)

    def test_corners_that_make_no_card_are_no_detection(self):
        crossed = CARD[[0, 2, 1, 3]]
        self.assertIsNone(tc.find(self.network([crossed, CARD]), self.photo, 256))

    def test_a_bad_second_look_leaves_the_first(self):
        found = tc.find(self.network([CARD, CARD[[0, 2, 1, 3]]]), self.photo, 256)
        np.testing.assert_allclose(found, CARD, atol=3)


class WeightsFile(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.path = Path(tmp.name, "best.pt")

    def refused(self):
        with self.assertRaises(SystemExit) as stopped:
            tc.load(self.path, "cpu")
        self.assertIn(str(self.path), str(stopped.exception))
        self.assertIn(f"delete or move it and run {tc.SCRIPT} again", str(stopped.exception))

    def test_a_damaged_one_is_refused(self):
        torch.save({"net": tc.CornerNet().state_dict(), "settings": tc.NETWORK, "photos": {}}, self.path)
        whole = self.path.read_bytes()
        for kept in (len(whole) // 2, 100, 0):
            with self.subTest(kept):
                self.path.write_bytes(whole[:kept])
                self.refused()
        # Each of these ends the reader with another error.
        for text in ("no weights at all", "text", "a", "c", "e", "(", "}", "\x80"):
            with self.subTest(text):
                self.path.write_text(text, encoding="utf-8")
                self.refused()

    def test_one_that_cannot_be_read_now_is_not_called_damaged(self):
        with (
            mock.patch.object(Path, "read_bytes", side_effect=PermissionError(13, "Permission denied")),
            self.assertRaises(SystemExit) as stopped,
        ):
            tc.load(self.path, "cpu")
        self.assertIn(str(self.path), str(stopped.exception))
        self.assertIn("Permission denied", str(stopped.exception))
        self.assertNotIn("delete", str(stopped.exception))

    def test_a_missing_one_is_refused(self):
        self.refused()

    def test_one_that_the_training_did_not_make_is_refused(self):
        whole = {"net": {}, "settings": tc.NETWORK, "photos": {}}
        odd = [(f"{key} is a list", {**whole, key: [1]}) for key in whole]
        for name, content in (("only values", tc.mobilenet().state_dict()), ("no network", {}), ("a list", [1]), *odd):
            with self.subTest(name):
                torch.save(content, self.path)
                self.refused()


class Network(unittest.TestCase):
    def test_the_starting_weights_fill_every_place_of_the_network(self):
        # The file of the starting weights isn't downloaded here: this one has its names and shapes, made backwards.
        net = tc.mobilenet()
        file = {}
        for theirs, ours in tc.timm_names(net).items():
            value = torch.rand_like(net.state_dict()[ours].float())
            file[theirs] = value[..., None, None] if theirs == "conv_head.weight" else value
        self.assertIn("blocks.2.0.se.conv_reduce.bias", file)
        self.assertEqual(file["blocks.5.2.conv_pwl.weight"].shape, (160, 960, 1, 1))
        self.assertEqual(len(file), 312)  # as many as the real file has
        tc.fill(net, file)
        torch.testing.assert_close(net.features[15].block[3][0].weight, file["blocks.5.2.conv_pwl.weight"])
        file.pop("conv_stem.weight")
        with self.assertRaises(KeyError):
            tc.fill(net, file)

    def test_gives_one_map_per_corner_and_is_smaller_than_sam2(self):
        net = tc.CornerNet().eval()
        with torch.inference_mode():
            out = net(torch.zeros(1, 3, 128, 128, dtype=torch.uint8))
        self.assertEqual(tuple(out.shape), (1, 4, 32, 32))
        # SAM 2.1 tiny, as corner_detection.py loads it, has 31.4 million.
        self.assertLess(tc.detector(net, 128, "cpu").parameters, 31_440_721 / 8)


if __name__ == "__main__":
    unittest.main()
