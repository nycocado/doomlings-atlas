package dev.nycocado.atlas.recognition

// Written by tools/recognition/kotlin_test_values.py with OpenCV 5.1.0. Don't edit it by hand.
internal val recognitionScenes =
    listOf(
        Scene(
            name = "tilted",
            width = 1300,
            height = 1730,
            looks =
                listOf(
                    listOf(44.3 to 38.6, 75.2 to 43.1, 68.7 to 85.4, 39.4 to 81.2),
                    listOf(38.4 to 25.7, 88.3 to 33.2, 77.9 to 101.6, 30.6 to 94.8),
                ),
            views =
                listOf(
                    """
                    7c74687c74682619255b141f8fce16c4dc22e7201f2c141f60dc1595cc127c74687c74687c74687c7468322059671b52
                    9ac84acfd556672653381b526cd549a1c6457c74687c74687c74687c746838198d6d1486a1ce7ed6dc8a2f20873e1486
                    72dc7da7cc797c74687c74687c74687c746853c0c288c3bbbb37b3f02dbe24babb59c3bb8d2db2c239ae7c74687c7468
                    7c74687c746848d7527ddcd8b122b7e6149d66d0b64edcac8314e5b824d47c74687c74687c74687c746836452b6b4324
                    9ea61cd3ad274349243c432470ad1ba5a5177c74687c74687c74687c74683e195e731458a7ce4fdcdc5b102058461458
                    79dc4eaecc4b7c74687c74687c74687c74684891937d928db16184e65e905b8f8d4f928d835e83b862807c74687c7468
                    7c74687c746840d7c775dcc1a922b8de14c384d0c147dcc07b14b7af24b47c74687c74687c74687c74683c7d57717dd8
                    a573beda73a30d7d90427d7d7673a7ab74d97c74687c74687c74687c7468451f307a1a29aec921e3d62c1725294c1a29
                    80d620b4c71c7c74687c74687c74687c74683754656c535e9f9856d49d61a8575e3e535e729d55a797517c74687c7468
                    """,
                    """
                    49dc7667dcac85dca7a4dc83c2dc91e1148e6e14751e148e3c14835a149879148f9735a04c35946a35ca8835c5a735a1
                    c535afe4bbac2cbb9321bbac3fbba15ebbb67cbbad9aa5be492ab2672ae8852ae3a42abfc22acde1c6ca1bc6b13ac6ca
                    3cc6bf5ac6d478c6cb97acdc1d14d13b140759141a7814de9614ecb5dce9d3dcd0f2dcc210dcde2edc9c4ddcd86bbbfb
                    208fef3e8f255c8f207b8fd8998f0ab86162d661d9f5610713618f3261115061086e68192d140e4b144469143f88141b
                    a61429c5dc26e3dc0d28dc2620dc1b3fdc305ddc277bbb3831dc2c4fdc626ddc5d8cdc39aadc47c91444e7142b061444
                    24143942144e6114457f35563e144b5c14817a147c991458b71466d6dc63f4dc4a13dc6331dc584fdc6d6edc648cbb75
                    41dc695fdc9f7ddc9a9cdc76badc84d91481f7146816148134147653148b7114828f35934e14886c14be8a14b9a91495
                    c714a3e6dca004dc8723dca041dc9460dcaa7edca19cbbb249dca667dcdc85dcd7a4dcb3c2dcc1e114be2214a54114be
                    3c14b35b14c87914bf9735d01f14c43d14fa5b14f57a14d19814dfb7dcdcd5dcc4f4dcdd12dcd131dce64fdcdd6dbbef
                    """,
                ),
            corners =
                listOf(
                    673.0105 to 1144.8767,
                    302.3391 to 1091.0884,
                    361.8969 to 548.8773,
                    753.8104 to 606.7018,
                ),
            straightened =
                listOf(
                    """
                    b014f197dccfbd93dfa314e2c9dcd7e96edad598d6fb14e2e1dcdf0714685f48ef14dcd9af14f295dcdcbb140aa1aba7
                    c6dce9ec1403d2dc4cf86be3de24fa0c3d4147dcec0f8090af61f494dcfbba14f4a0dc3ac514afea1497d0dc73f614f6
                    dbd21601dcd55b15e90cb2c9ac14f190dcedb6dc259c1401c01416e6dc20ccdc08f01424d6dcc9fb490d20142c06dc25
                    a2141887dc2fac8813b01426b6dc29dc141ec1912be614160fdc22f01428151434fbdc2a9adc3e7f492ca3142cc9144c
                    addc45d2142cb77d44dcdc315adc43e614290a143fe3dc418edc4bb4142a98dc39bddc35a1dc42c6143feba349cfdc44
                    f4142dd98445fd144c23dc5681a356a614458adc36afdc61d31442b89e52dc6651c0dc3ee5145b09dc66eebb5f12dc5b
                    6e146392dc6eb653679bdc50bf1465a7d16ac8dc5debdc7ed0145af4145418dc76fd14649c147080d271a4dc61c8147f
                    ac1466d01483b4dc6bd81480fc7782e0147204dc90e8146f87dc7fab5d778fdc94b31470962471ba6b83dedc7bc23e83
                    e514797a5886eddc6d11dc7d70149094dc7fad149b9bd394bf149aa2dc7dc6578deadc8acd14aaf0dc8a2f408df9dc90
                    """,
                    """
                    fcdc9fd9da8ff6dca9d21491eedca6cb1494a7dc95c414a7a080797c147299dc90753a9719208bf5dc8cd2dc7aee4695
                    ca1497e6dc93c3dc769fdc87bb148597dc6f7924898fdc86f0147c0cdc70e81680c4dc85e0147bbcdc84d8dc6fb5b061
                    90145dac7e7489dc84a31477051472e1dc57f6dc69d8146bf41d5dd07777acdc4fc8147ca3dc649714599bdc6576146a
                    1ab05bf6153f12dc4fed1452c9d95ae4bd61c0dc6b9c1459b7145d93dc42ae143d89365d85dc4505c065e1dc34d6144a
                    d89260dedc3fcf144eaa4b3ac5144ba1dc4d7c143d96d746f7dc3013dc4cee1449411420e4af28c0dc1fda1446b6dc25
                    d1d523ac901987143fa1dc220fdc2d1dc031f91430d3dc33ee5d34c9dc1ee41438bfdc039a392cb5142790dc19aa1404
                    0edc338f7e1b041419dedc18fa14cdd4141eb6b84dcadc53a41418bf14b19adc0774146b15dcb8ef140d093c08e4dcec
                    851426d9dcbfb3dca6ce1413a8dc90c2440a9ddc1c7714d0171420f2515d0cdc8de672dabb14e9dbdcebbe14ddcf5711
                    a9dc8cc414df9edcd989a7fa18dcebf2dcd60c14f3e696ec79c4cadadcdcb414dbcedcd9a814c3c214e19cdce6b514d9
                    """,
                ),
            shrunk =
                listOf(
                    """
                    ae14df9adccfbf55d5a583d0ccc1d9cf98e1d758ecc614ede4dcdc09146c9e88e316dae5ac14f091dcdfb71777ae3de0
                    c3dcb6e81466cecd83f377ddda41eda62c7f27c37f0cc392ab5ba490b8cdb514d8a5dc32c17968e614adcbdcc7f01493
                    b5563aa3cd8d28a4720b7193a7146e8c9587b1d226a7a085bc6231e15e5ac6dc1beb146485dc93f6c4151b196a30d919
                    a1150f86da2daaaa60bd1415b5dc1eda2c1ebebd2ce3142e1cdc2dee5c3112141ef5dc3598dc26945b2da15e31c5143c
                    abdc3ecf1529c53d36d85837b0ab34e3332707172f82dc3f8cdc3db1143494a231b95230aac23cc3143ce7413bcbdc43
                    f11437b65844f914411fdc4b7e4953a21446878246aadc52d01449b47a50d8264adbdc55e214590b815ae93e560edc55
                    7b146592dc6eb5475f99dc63bf1469b79a63c6ae5deadc66cf1463f3276224da6de3335f9b1b747f9372a2dc61c25b6f
                    ab3363cf1f7eb2dc76d63570f97e82de14813cdc78c33a6f86bc86a971788ddc91b01b6fab2975b85985dbdc8dbf9b80
                    e4147a3d3487eaab830fdb806f149792dc7fb2319498dc93bc149ea6dc80c36f86e6dc91cb149fed9086131b9ef5dc92
                    """,
                    """
                    f9dc977dd28ef3d798d014a6ebc99cc83987a5dca1c21e8a9e7c7c95147797dc9c732a99271d80f8dc8ad5dc84f2b281
                    cd1490d7d795c78e83a3dc8cbe14849bb87778159393dc87f3147110dc7bec9376c9dc79e41480c0b280cadb6fb9dc76
                    941469b02b798ddc638d2a76092264e59a6364dc70dd3375df6c6ed4256bb1dc54cd1463a77363871450a0dc527a1961
                    1bc957f0274c65dc55f01452ca9354e68a55c2dc55a21e66b9255995dc4aae9a4b8b5f4cb5bb490aa85be4dc3948144a
                    da5253c9dc3ed2333aae3c45c8174ba4dc3c8014499a7334faaf3f16dc47f25540a51435e75727c3dc2bde1441babe34
                    b3d82cb0b7218b141ea58b1d0fc93232d434e71425d8b120f26f2dcdd623d11426c4db1a9ea426b9142494d314a8320b
                    0edc239b8925131423e0dc21fa1469d53521bb4b95cbdc86a52e19c01b519bdc1b7c1434159398f017350b3828e6dc74
                    5f1488dacebbbaced8d02e8ca9d76ec4892a9fd8b67d146d191480f46d930fd66fe9aeb17314cfdddccabd1fb7d32dbd
                    acdc8ac614e8a1cbe883bfe91bb1e4f5dcde105ae9ea2be0397bdaddd0d5b814e4d2dccbab55d0c614d3a0dccb9e14d0
                    """,
                ),
            bestWayUp = 1,
            likely =
                listOf(
                    "card 5" to 0.122662,
                    "card 6" to -0.050032,
                    "card 4" to -0.107126,
                    "card 1" to -0.111010,
                    "card 3" to -0.167439,
                ),
        ),
        Scene(
            name = "cut by the edge",
            width = 400,
            height = 300,
            looks =
                listOf(
                    listOf(1.2 to 30.4, 80.3 to 14.8, 86.5 to 78.9, 6.7 to 90.2),
                    listOf(24.6 to 40.3, 102.4 to 12.9, 107.8 to 87.1, 30.2 to 98.5),
                ),
            views =
                listOf(
                    """
                    7c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c7468
                    7c74687c74687c74687c74687c74687c74687c74687c746835d11239ba2045ad2d51dc325ddc2869dc1775dc3581dc0f
                    8ddc1699dc1aa5dc30acd13c2e1e1c30362c3c433948143e5414346014236c144178141b8414229114269d143ca41e47
                    23d12724ba3830ad453cdc4a48dc4054dc2f60dc4d6cdc2778dc2e85dc3290dc4899d1521c1e321c3644274351341456
                    40144c4c143b58145964143370143a7c143e881454921e5d11c33c0faf501ba55d27cc6233cc583fcc474bcc6557cc3f
                    63cc4670cc4a7ccc6087c36742d14847ba5d53ad6a5fdc6f6bdc6477dc5483dc728fdc4c9bdc53a7dc57b3dc6db9d173
                    371e523a366946437653147b5f14706b146077147d8314588f145f9b1463a71479ae1e7d30d15d32ba753ead824adc87
                    56dc7d62dc6c6edc8a7adc6486dc6b93dc6f9fdc85a6d1887c74687c74687c74687c74687c74687c74687c74687c7468
                    7c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c7468
                    """,
                    """
                    7c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c7468
                    7c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c7468
                    7c74687c74687c74687c74687c74687c74687c746825141833dc304183134f14385edc2c6b431e7a142188dc22961436
                    7c74687c74687c74681a142628dc3e36832144144653dc3a61432c6f142f7ddc308b14447c74687c74687c74682f2534
                    3dcb4c4c812f5a255468cb48764b3a84253d92cb3ea025527c74687c74687c74684014424edc5a5d833d6b146279dc56
                    87434895144ba3dc4cb114607c74687c74687c7468168c5024646832764b408c704f64645d83566b8c5979645a878c6e
                    7c74687c74687c746827655e358b76437a5951657e608b726e6e647c65678a8b6898657c7c74687c74687c74683ddc6c
                    4b1484596d6767dc8d76148083ad7292dc75a01476aedc8a7c74687c74687c74687c74687c74687c74687c74687c7468
                    7c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c7468
                    """,
                ),
            corners =
                listOf(
                    278.8240 to -65.4042,
                    299.0286 to 204.1337,
                    16.5532 to 245.1943,
                    -3.2216 to 33.8111,
                ),
            straightened =
                listOf(
                    """
                    0000000000000000008a141486dc3181144a7bdc2c76dc497014436914439b14619d14800000000000000000006e1409
                    6716205edc3a6914558e4f3085144a7c476571dc516a145d0000000000005b140e51dc2786903f7bdc49711430651449
                    59dc617a805780dc5276146b00000000000058142272143865dc37573e2549143a7b14516cdc675e143d4f9753812d6b
                    00000000000060dc2251143641dc4a711426611431507a463fdc5a6e146e5cd9424cdc5700000053143341dc45581417
                    5ddc284a5d3937144c65dc5e5014703d8842697b5457dc6700000034143960dc484c141837bf2862dc374d144837dc57
                    6214674ca77735dc476114582bdc0f54141c3edc2a28dc385014453adc522214604adc5b32dc3c59144b41dc592a1467
                    4bdc0e33dc1a1a142642dc3129143e4fdc4936dc541c146142796d27dc794c14583414532c142410dc2e3614371b5a41
                    40dc4c251456494e602ddc6b509f7434147f18dc493c14540aa00e2d141711dc1e33142616dc2f3942371bdc403d1448
                    1fdc51414c5a22a66345146c0000000000002a14180bdc1e2cdc250d142b2ddc320ddc3a2ddc400d14482cdc4f0d4356
                    """,
                    """
                    0f145630dc4f111448319b4011dc3931dc3311142b3033250fdc1f2f141800000000000047146b263a6245145923dc51
                    42144820dc3f3d55371bdc2e38142616dc1e3214160c380e3e14531cdc5b39147e192e7432c36a3ddc5f29145545dc4b
                    20ca413b143716dc2d2e142336255151147d2c5c7846dc6c20145f3bc85454dc482d143c47dc301f142438af194edc0d
                    2c146546dc5641144937783b4fdc6d26145e3fdc505614432d613644dc2852141a2edc0d6314543adc6950dc74671464
                    3cdc5452144546dc353cdc2651142b45dc4639143700000059dc636ddc5142143f56cc6c69955a3d14484f143662dc25
                    34141346dc425814300000004fdc5261dc6a73146944dc55551441666c2d66144e46dc4556143266dc1e2f3909000000
                    67146453cb4e63144572dc625a144b4fd6355c141f6adc4877143244b21c00000000000079146486dc4b5262725fdc5a
                    6a144176dc2981dc5168dc3857142061140f0000000000006d145377dc7980145e8a144393144a5cc74d64dc326c1418
                    74143600000000000000000093147b68455d6e143f7514597bdc448198278658498b802c901410000000000000000000
                    """,
                ),
            shrunk =
                listOf(
                    """
                    00000000000000000087140f87d92d80584879dc2872dc4370145267143e9e525c9c1e7b0000000000000000006a140b
                    6731245ddc3e861453898c3484144f79966a6edc4b68146100000000000058141252dc2a8642437adc316e143360234c
                    59dc6586be477d7d5574146f0000000000006f14266e543b65dc1f569e284a143e776d546cdc5a5c14414b46567f7d6e
                    0000000201005ea4234d143742dc4b7034265e14324cda463fdc5b6c146f58b4474adc580000005217343fdc3c691418
                    5ddc2a498a3b3a144d60dc5f5024663bbe4366875555d66800000034143b5edc47491419387f2961dc394b144933dc57
                    6214694a6f7832dc485f14592cdc1154141e3cdc2b25d93851144639dc532a146146dc4a32dc3e57144c3ed95a291469
                    4ddc0f33dc1a2514263fdc312a143e4edb4934dc5437766141746d25dc794914593214532d142417dc2e351437185141
                    40dc4c241e5646226029dc6a49b07532147f1fdc4a3a1b540bb90f2d14170fdc1e30142617d72f38343719dc403a1449
                    1fdc513f8c5a1fb76243146c00000001230328141808ce1e2cc0250c142b2ac032099b392ddc400b144729dc4f0c8156
                    """,
                    """
                    0d3e5630dc4f12144834434110dc3a31d23313142b3314250fdc1f301418010e0100000046146b26356240145926dc50
                    41144821db3f402a371fdc2e39142618dc1e3526160e740e3d14521cdc703a147d181f7431b96930da5f2c145549dc4b
                    20d7403d143719d02d302b23347c505122812d2d774adc6b20145e3c7a5348dc4732143b47dc2f2114233c691843dc0d
                    2b146446dc563014483a663b4fdc6c27145e41dc505714432d473545dc282f141a30dc0d6114533ad37452dc73421663
                    3cdc5353144432d13440dc2551143933dc453d143700000058d56067dc4f44145159db6b699d583e334652163567dc24
                    35142548dc405c272f0000004d994f61dc7574146747dc5355153e677c2b4924544bdc4357142f68dc1c388409000000
                    76266353b44d65144a75dc6262144a50c5355f221f6fdc4877143246cd1d00000000000077146286da4b549e6f62dc5a
                    6a144077d22d84d95051d93857221f6314190000000000006b145277dc7482145c8e41419114555dc84a67dc30711416
                    7540350000000000000000009814766c885870143b7893597bdc4082672989904690152990140b000000000000000000
                    """,
                ),
            bestWayUp = 0,
            likely =
                listOf(
                    "card 1" to 0.842037,
                    "card 2" to 0.234179,
                    "card 0" to 0.123364,
                    "card 6" to 0.042077,
                    "card 5" to -0.011547,
                ),
        ),
        Scene(
            name = "second look fails",
            width = 1024,
            height = 768,
            looks =
                listOf(
                    listOf(50.4 to 40.2, 80.1 to 40.9, 79.3 to 82.6, 49.8 to 81.7),
                    listOf(24.6 to 40.3, 30.2 to 98.5, 107.8 to 87.1, 102.4 to 30.9),
                ),
            views =
                listOf(
                    """
                    7c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c7468
                    7c74687c74687c74687c74687c74687c74687c74687c74681b141339143d58143b77782196dc2cb5dc2dd4dc44f31422
                    12142431783d50dc2c6fdc2031dc324fdc5d6edc5b8d7841ac144bcb144dea146309dc4128dc4447785c66144c851440
                    3d14515b147b7a147999785fb8dc6ad7dc6bf6dc8215146034146253787b72dc6a91dc5e13147031149b5014996f787f
                    8edc89addc8bccdca1eb147f0a148229789a48dc8a67dc7e1fdc8f3ddcb95cdcb77b789d9a14a8b914a9d814c0f7dc9e
                    16dca03578b95414a873149c3514ae5314d97214d79178bdb0dcc7cfdcc9eedcdf0d14bd2c14c04b78d86adcc889dcbc
                    21dccd3fdcf75edcf57d78db9c14e6bb14e7da147e79dcdc98dcde3778775614e67514da17dcec35dc1754dc1573787b
                    921485b11487d0141defdc7b0edc7e2d78164c14866b147a7c74687c74687c74687c74687c74687c74687c74687c7468
                    7c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c74687c7468
                    """,
                    """
                    57dc256814417a14488b14469c142dae1450bfdc4ad1dc4be2dc3bf4dc3c05dc2917dc265b14366cdc527ddc598fdc57
                    a0dc3eb2dc61c3145bd5145ce6144cf8144d09143a1b14375e14476fdc6380dc6a92dc69a3dc4fb5dc72c6146dd8146d
                    e9145efb145f0c144b1e144867dc5978147589147c9b147aac1461be1484cfdc7ee1dc7ff2dc6f04dc7015dc5d27dc5a
                    6adc6a7b14868c148d9e148baf1472c11495d2dc8fe4dc90f5dc8107dc8118dc6e2adc6b73147c84dc9895dc9fa7dc9d
                    b8dc84cadca7db14a1ed14a2db149210149321148033147d761a8d87d6a998d6b0aad6aebbd695cdd6b8de1ab2f01ab3
                    081aa3131aa4241a91361a8e7fdc9f9014bba114c2b314c0c414a7d614cae7dcc4f9dcc50adcb51cdcb62ddca33fdca0
                    82afb09341cca441d3b641d1c741b8d941dbeaafd5fcafd60dafc61fafc730afb442afb18b14c29cdcdeaddce5bfdce3
                    d0dccae2dcedf314e70514e81614d82814d93914c64b14c36969d37a87ef8b87d49d87f4ae87dbc08717d169f8766945
                    8769e99969eaaa69d72969d457dce56814b57914088b14209c14edae1429bfdc4dd1dc57e2dc86f4dc7b05dce917dce6
                    """,
                ),
            corners =
                listOf(
                    405.8512 to 196.6688,
                    644.0961 to 202.9039,
                    637.2581 to 537.1534,
                    402.3268 to 529.7386,
                ),
            straightened =
                listOf(
                    """
                    9edc5fa8dc6fb2dc48bc144bc7146ad0dc5bdadc60e4dc78ee1463f91461039d710c2a60b6dc63c0dc89cadc63d3144e
                    de146be8dc5cd88a60bd1777c6dc60d0dc5ddb1b6ce5145a8fdc6999b08ea33c7faddc6ab7dc6dc16477cc1461d61476
                    e0dc5ee9dc68f49368ea147ba82c6eb21492bc1489c6dc86d0dc6fdac195e51477ef1474f9dc71036a892d1473addc8f
                    be6b73c81496b2148d9ddc95a7dc71b19e9fbbcb96c5dc8ad01491da1493e41494eedc8996ac78a0599aabd390b51498
                    bf1480c914a0d3dc9fdddcaae86597f21490fc149b06dc83ad1482b8dc9ec2dc93cd179bd7149de114a0ebdc9fd8dcb1
                    bfc495caa08cd5dc97df1483ad149b8fdca399dc97a4679dae14b6b97fa1c3149fcd14b0d714b2e1dc8cecdcb8f714a5
                    9a14b4a4dca7ae88a2b93aa0c3dcb7cedcabd8149fe214afec14d1f7dcac70dccc0c54b2b0dccbbb14abc514becf14b0
                    d9dcb9e4dcc8e348afc414aec314cecec0c2d83dc8e220acb2dcd09214b79b14d9a614ccb0dcbbbadce3c58ccecfd3c8
                    dadccce414beef14c4f914ca9ddcd5a714d1b114e4bc53e8c617bdd014e4db14dfe5dce7f0dccafa4fce0514bf1014e1
                    """,
                    """
                    2f14dc0714d5fd14d0f3dcdee8dcc3de95c8d314dec814cdbeafc1b429cda914c29fdcdc7c14baf314dae914cbdfdce0
                    d4dcc0cadcb1bf73c2b5dccbaa45b5a014b29514be8bdcd3e774b8dd14d9d214abc861cebe14c1b314b2cedcb5dfdcca
                    d495b2ca14adbf14bab5dcb9272bb706dcb7fbdc9af114aee714c2dc14b2d2dcb4c8dcb0bedcb0b314aaa954b69e1aa0
                    fb1496f1dca7e7dc9ddc5fa7d214c3c714b2bddcb3b3b594a936ad9fdca794dcb2891989e31489d9dcabcfdca1c5c8a9
                    ba95a6c1dcafdf14b2db1485d114abc7dca4bddcaeb259840b8d8e3a1494f714a5ed148ee3dc87d8dc90ce25abc31484
                    b91499afdca0a5dca99b807ff3dc94e81c75de1488d4146ecadc86c0dc72b6818dab6182a1da7d97148e9914a5b7167a
                    dcdc8dd2927964146cfd2a70f34f87e91472e01470d5dc80cbdc64c11473b71496ad147508146bf9147eefdc6fe4dc72
                    da1489d01473c6146fbcdc7fb2dc61a814579e147c947170e91466df1482d5dc72cbdc74c11d87b71473bd466ed8377d
                    d9145ecf9353c4dc61badc6b0f1466053f6bfb4076f1146ce76c68dddc73d3dc6dc9147bbf145bb5474fabdc55a1dc66
                    """,
                ),
            shrunk =
                listOf(
                    """
                    a0dc64aadc6db4db57be1450c8146cd2da59dcdc57e6dc66f01762fa3b59046a620e1e5ab4dc69bedc81c7dc6dd11468
                    dc146ee6b964e8c25cd76e67cacb60cedc5ed8925fe214668ddc6e97d18ca1977dabb37cb5dc70bf7f7cc9146ed31472
                    dddc62e7dc74f1d36bf71482a61d73af1492b91484c3db86cddc71d7bf92e11486ec148af6dc7322be880f688649d287
                    bd3878c51496bc1487a8d28aa6d975b0b09bba9993c4d69dce268bd9148be3148feddc81956d7d9f369aa9938ab34b8d
                    be1481c8149dd2dc96dcdca0e66996f01488f8149614dc7fac4d84b6dc9fc0dc90ca8a90d51496df149ee9dc95e9dc9f
                    d3b89cc05b88d2b7addd1490bc2892a9dca39cdc9da1bf9bac14adb63ba3c15a99cb1aa1d514b2dfdc99e9dcbff433a7
                    9a19a6a4d2a7ae95b1b835b0c3dcb9cddcb4d74fa8e214adec14c9f6dcb385dcbe0b8facafcbbdba14afc414c8ce14c7
                    d9dcbce3dccde39ac0cf14c6c314cecdc0bad764bae11cb6b9dccea214bc9c14d7a414d7afdcbdb9dbddc3b1d0ce98d8
                    d9d6cce337c2ed14bdf714d29bdcd8a514d0af14deb92cddc45ac1ce1ce1d914d5e3dcdaeedccbf88bd93414d30e14d9
                    """,
                    """
                    1b14dd0514d5fb14d3f1dce7e6dcccdca8c4d214cfc723d8bc70c6b21dc4a814cc9ddcd53114c7f514d9eb14bfe1dbd5
                    d6dcbdccd3b7c234c2b89ac7ac53b9a214b79814c98ddcc4e93eb3df14d3d514a7caa6bdc04abeb614b4b8dcbecddcae
                    d692b2cc14b3c214c5b7d3ad8e85b224bfba97dca2f46db3e914bfdf14b5d5dcbdcbdc9dc0c6b0b614b0ac1fc1a1829b
                    fa1aa1f2dcabe8dca5debbacd314bcc814b4bed9bbb4c096aa63aea0d6ad96dcbc8c5a8ee4148adadca6d0dca6c6d696
                    bc61acbabba6cc39b0d91495d314a6c9dca5bedcb7b493890d5086184394f6169aef1481e4dc90dadc8cd08098c61493
                    bb1495b1dc96a7dca89dad84f5dc8ceb327ce0147fd6147cccdc84c2dc79b8c182ae2991a3817e9929809314939e157f
                    dcdc8cc38d79741474f6347ef46285ea1f75e01479d6dc90cbdc6bc1296ab7147cad147a193d77f7237ef0dc77e6dc7f
                    db1486d11476c71478bddc8bb3dc61a9565d9f1d6c955575ea1462e0147dd6dc79cddc71c22681b91675b73178c76f7c
                    d5235ed05858c6dc64bcdc7019146107266bf78371f33257e8866ddfdc6ad5dc72cb1965c1145bb72955addc5fa3dc6a
                    """,
                ),
            bestWayUp = 0,
            likely =
                listOf(
                    "card 5" to 0.177168,
                    "card 3" to 0.111820,
                    "card 4" to 0.029234,
                    "card 6" to -0.075951,
                    "card 2" to -0.473923,
                ),
        ),
    )
