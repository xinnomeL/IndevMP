package coop;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

enum BuildProfile {
    INFDEV_20100320("inf-20100320", "7f1c48fc6d61dd0cbfd41b84fb0b0a22944aa02c", false, false, false, false, 0),
    INFDEV_20100321_1857("inf-20100321-1857", "2c89471a81858d37ab0b01e042131878b6853b38", false, false, false, false, 0),
    INFDEV_20100325_1640("inf-20100325-1640", "99da3b55b4db292faca59824e3ec76bf53a7eae6", false, false, false, false, 0),
    INFDEV_20100327("inf-20100327", "47b1b32430a211520993552ba0a5e00c1af44724", false, false, false, false, 0),
    INFDEV_20100330_1611("inf-20100330-1611", "a34585fe4eac38c44cc80b413236cb47d4004dae", false, false, false, false, 0),
    INFDEV_20100413_1953("inf-20100413-1953", "7b39167f14d9f0ce7af6819433856be7b82d2412", false, false, false, false, 0),
    INFDEV_20100414("inf-20100414", "86dd3b1558352b38d4d15c7ec51b9131bd7aed4b", false, false, false, false, 0),
    INFDEV_20100415("inf-20100415", "a91c9d8e0184eda610213b1a5425fbfa078cb191", false, false, false, false, 0),
    INFDEV_20100420("inf-20100420", "27010a5137abd2c8d8df85e99c14f5406ec197b3", false, false, false, false, 0),
    INFDEV_20100607("inf-20100607", "7bbf38d53dd47753af266be4e1c5865342a26974", false, false, false, false, 0),
    INFDEV_20100608("inf-20100608", "a9efb36c142bf835d3d410150856dc9ceeaae81b", false, false, false, false, 0),
    INFDEV_20100611("inf-20100611", "421318a554f17463a56a271d08e9597941d066d9", false, false, false, false, 0),
    INFDEV_20100615("inf-20100615", "47518a623da068728b50b4b53436dea4621b7bf8", false, false, false, false, 0),
    INFDEV_20100616_1808("inf-20100616-1808", "510dcdef7e982fa5a98ed73199a89d34c28f6838", false, false, false, false, 0),
    INFDEV_20100617_1205("inf-20100617-1205", "06641eca013fe5032a5f1a9d1289599f0970a735", false, false, false, false, 0),
    INFDEV_20100617_1531("inf-20100617-1531", "d3eb1dce5a6c86dd0d6483ba56223276dcf32c30", false, false, false, false, 0),
    INFDEV_20100618("inf-20100618", "89eab2c1a353707cc00f074dffba9cb7a4f5e304", false, false, false, false, 0),
    INFDEV_20100624("inf-20100624", "644c050e846035e06a6637bffa2afee1e5769c8c", false, false, false, false, 0),
    INFDEV_20100625_0922("inf-20100625-0922", "990b531a26ae8e475032915938763c12cdb2dcf9", false, false, false, false, 0),
    INFDEV_20100625_1917("inf-20100625-1917", "d9fc6416186e1454945ab135f37c730c7d2c1adc", false, false, false, false, 0),
    INFDEV_20100627("inf-20100627", "4d31259a71c5886b987b9eca6034ca5552079eed", false, false, false, false, 0),
    INFDEV_20100629("inf-20100629", "eb50bce3cb542488b3039aa0f4c3c0ec7595ab24", false, false, false, false, 0),
    INFDEV_20100630_1340("inf-20100630-1340", "121fff417950ad72005ca4d882ca6269e874547b", false, false, false, false, 0),
    INFDEV_20100630_1835("inf-20100630-1835", "88c1931650b0e5be349017e124a7785a745111e9", false, false, false, false, 0),
    ALPHA_1_0_1_01("a1.0.1_01", "02c57723da508aab36455782904bfd6e3e1023e6", false, false, false, false, 0),
    ALPHA_1_0_2_01("a1.0.2_01", "7457e763ad81eee1e63628d628647f53806dab7c", false, false, false, false, 0),
    ALPHA_1_0_2_02("a1.0.2_02", "4f9ce27cfc6394af533fde11a90b6a233dd908bf", false, false, false, false, 0),
    ALPHA_1_0_3("a1.0.3", "31e9736457ef3e0bfea69c720137a1bd8ba7caae", false, false, false, false, 0),
    ALPHA_1_0_4("a1.0.4", "c4a1074d4b82b4409cd58c7f9eab2023740c4488", false, false, false, false, 0),
    ALPHA_1_0_4_LAUNCHER("a1.0.4-launcher", "e5838277b3bb193e58408713f1fc6e005c5f3c0c", false, false, false, false, 0),
    ALPHA_1_0_5("a1.0.5", "fe189e91a3e7166d46fad8ce53ba0ce34b4c5f97", false, false, false, false, 0),
    ALPHA_1_0_5_2149("a1.0.5-2149", "fe189e91a3e7166d46fad8ce53ba0ce34b4c5f97", false, false, false, false, 0),
    ALPHA_1_0_5_01("a1.0.5_01", "73f569bf5556580979606049204835ae1a54f04d", false, false, false, false, 0),
    ALPHA_1_0_6("a1.0.6", "5f26478ce68ead9fc1e3557645ebbd4ce15434a6", false, false, false, false, 0),
    ALPHA_1_0_6_01("a1.0.6_01", "39b27a069c84f7cc9ec51016b04606287abe4510", false, false, false, false, 0),
    ALPHA_1_0_6_03("a1.0.6_03", "a7cff59dff577866bda2855a88381c9fb6167b50", false, false, false, false, 0),
    ALPHA_1_0_7("a1.0.7", "4432fd447b644b033499bd32f2c8441753ade34a", false, false, false, false, 0),
    ALPHA_1_0_8_01("a1.0.8_01", "d8cf8d4bb7ef7e244c367966e859f9d5e4a3839d", false, false, false, false, 0),
    ALPHA_1_0_9("a1.0.9", "282a23b83310c1e56b46c6e7362dad6a1f448ca0", false, false, false, false, 0),
    ALPHA_1_0_10("a1.0.10", "f3ce3c8dade481981114ac0a59fe0b554504cd9a", false, false, false, false, 0),
    ALPHA_1_0_11("a1.0.11", "d7ceb02909d0e1031a99ff4d8053d3f4abfbb2da", false, false, false, false, 0),
    ALPHA_1_0_12("a1.0.12", "7e66f054416d2a103417abab6fe1f426c9551e0e", false, false, false, false, 0),
    ALPHA_1_0_13("a1.0.13", "3ed66eb6ab40d3b71235c7fc1064575821ce1830", false, false, false, false, 0),
    ALPHA_1_0_13_01("a1.0.13_01", "7d6efcd302b730c834a9d8040584bf71a7f97d02", false, false, false, false, 0),
    ALPHA_1_0_13_01_1038("a1.0.13_01-1038", "bb680bcaa6334c73d10bba7c7a29b4c112d4cdce", false, false, false, false, 0),
    ALPHA_1_0_13_01_1444("a1.0.13_01-1444", "7d6efcd302b730c834a9d8040584bf71a7f97d02", false, false, false, false, 0),
    ALPHA_1_0_14("a1.0.14", "5f2965a915fa9f040e6f908cf64e1ee5ba1db44e", false, false, false, false, 0),
    ALPHA_1_0_14_1603("a1.0.14-1603", "439be76e595fa0850636bd2a2ba991b30c651c7f", false, false, false, false, 0),
    ALPHA_1_0_14_1659("a1.0.14-1659", "5f2965a915fa9f040e6f908cf64e1ee5ba1db44e", false, false, false, false, 0),
    ALPHA_1_0_14_1659_LAUNCHER("a1.0.14-1659-launcher", "9b4b90d8def2a680b7c9eca40dd03e2266c8977a", false, false, false, false, 0),
    ALPHA_1_0_15("a1.0.15", "03edaff812bedd4157a90877e779d7b7ecf78e97", false, false, false, false, 0),
    ALPHA_1_0_16("a1.0.16", "98ce80c7630ccb3bb38687ff98bfd18935d49a57", false, false, false, false, 0),
    ALPHA_1_0_16_01("a1.0.16_01", "dafa923dfc1034c995380ff958dc4e3745001998", false, false, false, false, 0),
    ALPHA_1_0_16_02("a1.0.16_02", "b45ada7f4f421298be217e805d2ccd41e3421c6a", false, false, false, false, 0),
    ALPHA_1_0_17_02("a1.0.17_02", "39f20ee472a40322e034643a8d1668836f5052bd", false, false, false, false, 0),
    ALPHA_1_0_17_03("a1.0.17_03", "d0bfecc9966d6106b304dd219cf73f5e6670203b", false, false, false, false, 0),
    ALPHA_1_0_17_04("a1.0.17_04", "61cb4c717981f34bf90e8502d2eb8cf2aa6db0cd", false, false, false, false, 0),
    ALPHA_1_1_0("a1.1.0", "66e8319d9b34662cdaf985ec3c1e0e926fcad46e", false, false, false, false, 0),
    ALPHA_1_1_0_101847("a1.1.0-101847", "ea8db151ce4d1b2d4c60beb6ebc0abb65e8d7444", false, false, false, false, 0),
    ALPHA_1_1_0_101847_LAUNCHER("a1.1.0-101847-launcher", "d58d1db929994ff383bdbe6fed31887e04b965c3", false, false, false, false, 0),
    ALPHA_1_1_0_131933("a1.1.0-131933", "66e8319d9b34662cdaf985ec3c1e0e926fcad46e", false, false, false, false, 0),
    ALPHA_1_1_1("a1.1.1", "6a7c34f0cfc8607fa6ecf171df33a316ab927ced", false, false, false, false, 0),
    ALPHA_1_1_2("a1.1.2", "f9b4b66f9c18bf4800d80f1c8865a837f92c6105", false, false, false, false, 0),
    ALPHA_1_1_2_01("a1.1.2_01", "daa4b9f192d2c260837d3b98c39432324da28e86", false, false, false, false, 0),
    ALPHA_1_2_0("a1.2.0", "43ffc4de410512c3ca10dd5cd9812ea5df5dc0ed", false, false, false, false, 0),
    ALPHA_1_2_0_2057("a1.2.0-2057", "43ffc4de410512c3ca10dd5cd9812ea5df5dc0ed", false, false, false, false, 0),
    ALPHA_1_2_0_01("a1.2.0_01", "332bfe7bf26f6a5cc93ee85e6759ce33784409d0", false, false, false, false, 0),
    ALPHA_1_2_0_02("a1.2.0_02", "b99da0a683e6dc1ade4df1bf159e021ad07d4fca", false, false, false, false, 0),
    ALPHA_1_2_0_02_LAUNCHER("a1.2.0_02-launcher", "8632ea716fd083c2975f16d612306fd80bee46db", false, false, false, false, 0),
    ALPHA_1_2_1_01("a1.2.1_01", "e4226f9ba622634e3101681bc641eec7ee9e72fd", false, false, false, false, 0),
    ALPHA_1_2_2("a1.2.2", "1c28c8431392641045b59e98a81877d7c94ff0ca", false, false, false, false, 0),
    ALPHA_1_2_2_1624("a1.2.2-1624", "7d9d85eaca9627d3a40e6d122182f2d22d39dbf9", false, false, false, false, 0),
    ALPHA_1_2_2_1938("a1.2.2-1938", "1c28c8431392641045b59e98a81877d7c94ff0ca", false, false, false, false, 0),
    ALPHA_1_2_3("a1.2.3", "f4be258122cb62208b350cd2068685ad859bb447", false, false, false, false, 0),
    ALPHA_1_2_3_01("a1.2.3_01", "1d46e65022f3a7cf4b8ad30ee5a8d52b3b2b9486", false, false, false, false, 0),
    ALPHA_1_2_3_01_0956("a1.2.3_01-0956", "63b19d725f041910d3adf7c9bbbc5f0e433e2b40", false, false, false, false, 0),
    ALPHA_1_2_3_01_0958("a1.2.3_01-0958", "1d46e65022f3a7cf4b8ad30ee5a8d52b3b2b9486", false, false, false, false, 0),
    ALPHA_1_2_3_02("a1.2.3_02", "dc61158e1df763f87483abb6ab540dc1c42e63c4", false, false, false, false, 0),
    ALPHA_1_2_3_04("a1.2.3_04", "7f60cb9d0d40af20001d15287b78aa26a217a910", false, false, false, false, 0),
    ALPHA_1_2_3_05("a1.2.3_05", "cce2759614f05c7dd46670a536c006056b779a8f", false, false, false, false, 0),
    ALPHA_1_2_4_01("a1.2.4_01", "7be6298b05d1b0832ab45467a87a425640bc6bf0", false, false, false, false, 0),
    ALPHA_1_2_5("a1.2.5", "f48c7b6442ad8d01099ecee1c7c7332f1b1a80da", false, false, false, false, 0),
    ALPHA_1_2_6("a1.2.6", "a68c817afd6c05c253ba5462287c2c19bbb57935", false, false, false, false, 0),
    INFDEV_20100316("inf-20100316", "ad7b3cd706098ac05c7dba61dacb40bafcd47db6", false, false, false, false, 0),
    INFDEV_20100313("inf-20100313", "65a00a10001978538ab8eef1a2533f47d4ecbe23", false, false, false, false, 0),
    INFDEV_20100227("inf-20100227-1433", "78ba00379a9c55e692a55c9b9464a2c7f46281a9", false, false, false, false, 0),
    RUBY_132211("rd-132211", "393e8d4b4d708587e2accd7c5221db65365e1075", false, false, false, false, 0),
    RUBY_132328("rd-132328", "12dace5a458617d3f90337a7ebde86c0593a6899", false, false, false, false, 0),
    RUBY_160052("rd-160052", "b100be8097195b6c9112046dc6a80d326c8df839", false, false, false, false, 0),
    RUBY_161348("rd-161348", "6323bd14ed7f83852e17ebc8ec418e55c97ddfe4", false, false, false, false, 0),
    CLASSIC_11_DEV("c0.0.11a", "3a799f179b6dcac5f3a46846d687ebbd95856984", false, false, false, false, 0),
    CLASSIC_13_DEV("c0.0.13a", "936d575b1ab1a04a341ad43d76e441e88d2cd987", false, false, false, false, 0x271bb788),
    CLASSIC_12_03("c0.0.12a_03", "501ea8a6274faffe0144d3b24ed56797ce0765ff", false, false, false, false, 0),
    CLASSIC_13_03("c0.0.13a_03", "0dfaef8e5408882416da6815e2f90a9f66d73d37", false, false, false, false, 0x271bb788),
    CLASSIC_14_08("c0.0.14a_08", "e8aa74a5bee547097375d44ffb2e407b2ea8ee4d", false, false, false, false, 0x271bb788),
    CLASSIC_TEST_1("c0.0.15a", "51b159eb1ba6d420a64708d116913d51d307f769", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_16A_02("c0.0.16a_02", "741eb3f84097fdcc0327230e018a0f8cd39addfb", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_16A_02_081047("c0.0.16a_02-081047", "741eb3f84097fdcc0327230e018a0f8cd39addfb", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_17A("c0.0.17a", "ca840460a6589552c9d1978ca121bf3e7c16a010", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_17A_2014("c0.0.17a-2014", "ca840460a6589552c9d1978ca121bf3e7c16a010", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_18A_02("c0.0.18a_02", "a78468abd491d6c661c000f60d6270a692ba4710", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_19A_04("c0.0.19a_04", "755b0d1342fad7113af015225c3f7708e284041c", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_19A_06("c0.0.19a_06", "e2b248f1013933af9f801729418409fb7198de1b", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_19A_06_0137("c0.0.19a_06-0137", "e2b248f1013933af9f801729418409fb7198de1b", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_20A_01("c0.0.20a_01", "c2f8fddde4691d7c567c0c049ad4d03eb6b9e61c", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_20A_02("c0.0.20a_02", "5ac6fe5e1d919d129d0df86dbd57fea6c2729403", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_21A("c0.0.21a", "83b6483feb88136b6b4662b553d8f80f5f88efa5", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_21A_2008("c0.0.21a-2008", "83b6483feb88136b6b4662b553d8f80f5f88efa5", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_22A_05("c0.0.22a_05", "85159cea8663ed720be88ca0ee008a5830b0829a", false, false, false, false, 0x271bb788),
    CLASSIC_0_0_23A_01("c0.0.23a_01", "b9884f960f2b28a36b34db3447963f1ff4058aa4", false, false, false, false, 0x271bb788),
    CLASSIC_0_28_01("c0.28_01", "7ccde270abacd028d3618be99537ccf7071a605b", false, false, false, false, 0x271bb788),
    CLASSIC_0_29("c0.29", "35d5d6e55ab29094c8599d100bb8cafca0b9cd65", false, false, false, false, 0x271bb788),
    CLASSIC_0_29_01("c0.29_01", "bb5e7f1c231f45fd630f30a75570937c103f5b55", false, false, false, false, 0x271bb788),
    CLASSIC_0_29_02("c0.29_02", "6a6f92b691f9d6b7ca991a6db8a1cfc6e319815b", false, false, false, false, 0x271bb788),
    CLASSIC_0_30_C("c0.30-c", "51bc951530207b538596941a6f353f87dfc24233", false, false, false, false, 0x271bb788),
    CLASSIC_0_30_C_1900("c0.30-c-1900", "51bc951530207b538596941a6f353f87dfc24233", false, false, false, false, 0x271bb788),
    CLASSIC_0_30_C_1900_RENEW("c0.30-c-1900-renew", "54622801f5ef1bcc1549a842c5b04cb5d5583005", false, false, false, false, 0x271bb788),
    CLASSIC_0_30_01C("c0.30_01c", "54622801f5ef1bcc1549a842c5b04cb5d5583005", false, false, false, false, 0x271bb788),
    SURVIVAL_TEST_30("c0.30-s", "619ea74c6d0ae5c0125d1e31e299105e100139ab", false, false, false, false, 0x271bb788),
    SURVIVAL_TEST_30_1858("c0.30-s-1858", "619ea74c6d0ae5c0125d1e31e299105e100139ab", false, false, false, false, 0x271bb788),
    SURVIVAL_TEST_27("c0.27_st", "aff4060249dd6152012218e120d7aad5e758de83", false, false, false, false, 0x271bb788),
    SURVIVAL_TEST_25("c0.25_05_st", "349630cb1b895335c38b499f84dc28d9f8a38513", false, false, false, false, 0x271bb788),
    SURVIVAL_TEST_24("c0.24_st_03", "0b387d2087eda894fae4af00de5ac202dbffa7c", false, false, false, false, 0x271bb788),
    DECEMBER_23_1459("in-20091223-1459", "94ee2e7aa7d093fa8dfc684baa8bd8afe002580f", false, false, false, false, 0x49435718),
    DECEMBER_31_2255("in-20091231-2255", "3161652a6835c61817fda6fe13245c57528ed418", false, false, false, false, 0x49435717),
    JANUARY_04_2258("in-20100104-2258", "38958105bfe0f7064b3c4996905cb6978d4d4b0b", false, false, false, false, 0x49435716),
    JANUARY_10("in-20100110", "a0b58472ebf12f7e562b09b8a51dcb4cacc57005", false, false, false, false, 0x49435715),
    JANUARY_24_2310("in-20100124-2310", "2cd03bcfc26c95bcf31b5d5e1d4dda7dc071ca6a", false, false, false, false, 0x49435714),
    JANUARY_25("in-20100125", "baf0c7b1e231f0984e1c35e27f38eea2743f8ee2", false, false, false, false, 0x49435713),
    JANUARY_28_2304("in-20100128-2304", "3f2418f906d438b26ae6c9dbbadf3942f5845504", false, false, false, false, 0x49435712),
    JANUARY_29_1452("in-20100129-1452", "03b858d31c090b629f406aa1d548ac7b25341f02", false, false, false, false, 0x49435711),
    JANUARY_30("in-20100130", "c871e820d5356b88b3ad854789162f8b9227c80c", false, false, false, false, 0x49435710),
    JANUARY_31_2244("in-20100131-2244", "3522a5de5641e90199b835e02f05aa0fb3d0ef5d", false, false, false, false, 0x4943570f),
    FEBRUARY_01_0025("in-20100201-0025", "1f2ca31fc761207bcabc07f0cf4b725a9a3286e4", false, false, false, false, 0x4943570e),
    FEBRUARY_01_2227("in-20100201-2227", "38d4df5132077ac60f0bdf67564f5fff4ee309e2", false, false, false, false, 0x4943570d),
    FEBRUARY_02_2330("in-20100202-2330", "b2abb22e001abf01ca7555ced5d6024350955d70", false, false, false, false, 0x4943570c),
    FEBRUARY_06_2103("in-20100206-2103", "049b002cdd164e5c5e9b78780b12ab4dc2e80120", false, false, false, false, 0x4943570b),
    FEBRUARY_07_1101("in-20100207-1101", "054e3d3f4e2c0463f80aa323767e018e6c23c1cd", false, false, false, false, 0x4943570a),
    FEBRUARY_07_1703("in-20100207-1703", "fa8525be5612d00f6001be7d4cdb764b66e88f9d", false, false, false, false, 0x49435709),
    FEBRUARY_12_1210("in-20100212-1210", "5275aaf68d6388ef8278b575e95ae83ad641fe3e", false, false, false, false, 0x49435708),
    FEBRUARY_12_1622("in-20100212-1622", "f1ae7e37e52b33753b35402e581eb65dc5bba877", false, false, false, false, 0x49435707),
    FEBRUARY_13("in-20100213", "e6bb9306dab60626ba6ffd24fc9742fd272f5acb", false, false, false, false, 0x49435706),
    FEBRUARY_14("in-20100214", "dcbe38d0e4ac2caec7e5c0f9ebcb0ec9179dcdff", false, false, false, false, 0x49435705),
    FEBRUARY_18_0016("in-20100218-0016", "2ba9e9a2bdac1e8af6a36819e9bb01375889b078", false, false, false, true, 0x49435704),
    FEBRUARY_19("in-20100219", "af3d7f95ca75e130a9c5c74be0a9c09600a15686", true, false, true, true, 0x49435703),
    FEBRUARY_23("in-20100223", "801ce486bb7fd1b43a56bc5d226dfb1370c08678", true, true, true, true, 0x49435702);

    static final BuildProfile CURRENT = readBuild();
    static final boolean REWRITE = CURRENT.alpha()
            && BuildProfile.class.getResource("/alphamp-rewrite.txt") != null;
    final String id;
    final String checksum;
    final boolean furnaces;
    final boolean paintings;
    final boolean toolGatedDrops;
    final boolean separateArmor;
    final int saveMagic;

    BuildProfile(String id, String checksum, boolean furnaces, boolean paintings, boolean toolGatedDrops,
                 boolean separateArmor, int saveMagic) {
        this.id = id;
        this.checksum = checksum;
        this.furnaces = furnaces;
        this.paintings = paintings;
        this.toolGatedDrops = toolGatedDrops;
        this.separateArmor = separateArmor;
        this.saveMagic = saveMagic;
    }

    boolean earlyClassic() {
        return survivalTest() || this == CLASSIC_TEST_1 || this == CLASSIC_14_08 || this == CLASSIC_13_03 || this == CLASSIC_12_03 || this == CLASSIC_13_DEV || this == CLASSIC_11_DEV || id.startsWith("rd-") || classicMP();
    }

    boolean classicMP() {
        return id.startsWith("c") && !survivalTest() && this != CLASSIC_TEST_1 && this != CLASSIC_14_08
            && this != CLASSIC_13_03 && this != CLASSIC_12_03 && this != CLASSIC_13_DEV && this != CLASSIC_11_DEV;
    }

    String multiplayerName() {
        if (REWRITE) return "AlphaMP Rewrite";
        return alpha() ? "AlphaMP" : infdev() ? "InfdevMP" : survivalTest() ? "STMP" : classicMP() ? "ClassicMP" : earlyClassic() ? "PCMP" : "IndevMP";
    }

    boolean survivalTest() {
        return this == SURVIVAL_TEST_30 || this == SURVIVAL_TEST_30_1858
                || this == SURVIVAL_TEST_27 || this == SURVIVAL_TEST_25 || this == SURVIVAL_TEST_24;
    }

    boolean infdev() {
        return id.startsWith("inf-") || alpha();
    }

    boolean alpha() { return id.startsWith("a1."); }

    boolean alphaUsesPlayerList() {
        return alpha() && this != ALPHA_1_0_1_01 && this != ALPHA_1_0_2_01 && this != ALPHA_1_0_2_02;
    }

    boolean alphaInventoryCursor() {
        return alpha() && ordinal() >= ALPHA_1_0_17_02.ordinal();
    }

    boolean alphaNether() { return alpha() && ordinal() >= ALPHA_1_2_0.ordinal(); }

    boolean alphaVanillaMultiplayer() { return alpha() && ordinal() >= ALPHA_1_0_15.ordinal(); }
    boolean alphaCountedPickup() { return alpha() && ordinal() >= ALPHA_1_0_10.ordinal(); }
    boolean alphaBoats() { return alpha() && ordinal() >= ALPHA_1_0_6.ordinal(); }
    static final boolean REWRITE_BOATS = REWRITE && CURRENT.alphaBoats()
            && BuildProfile.class.getResource("/alphamp-boats.txt") != null;

    static final boolean REWRITE_VEHICLE_SAVES = REWRITE && CURRENT.alpha()
            && BuildProfile.class.getResource("/alphamp-vehicle-saves.txt") != null;

    static final boolean REWRITE_CART_VARIANTS = REWRITE && CURRENT.alpha()
            && CURRENT.ordinal() >= ALPHA_1_0_14.ordinal()
            && BuildProfile.class.getResource("/alphamp-cart-variants.txt") != null;

    static final boolean REWRITE_FISHING = REWRITE && CURRENT.alphaNether()
            && BuildProfile.class.getResource("/alphamp-fishing.txt") != null;

    boolean isFurnace(int block) {
        return furnaces && (block == 61 || block == 62);
    }

    String worldDataMethod() {
        return !separateArmor && !usesFebruary02Engine() ? "m_35116118" : "m_65105597";
    }

    int horizontalLookSign() {
        return !separateArmor ? -1 : 1;
    }

    float avatarYawOffset() {
        return horizontalLookSign() < 0 ? 180f : 0f;
    }

    boolean avatarRendererUsesFeet() {
        switch (this) {
            case JANUARY_24_2310:
            case JANUARY_25:
            case JANUARY_28_2304:
            case JANUARY_29_1452:
            case JANUARY_30:
            case JANUARY_31_2244:
            case FEBRUARY_01_0025:
            case FEBRUARY_01_2227:
            case FEBRUARY_02_2330:
            case FEBRUARY_06_2103:
            case FEBRUARY_07_1101:
            case FEBRUARY_07_1703:
            case FEBRUARY_12_1210:
            case FEBRUARY_12_1622:
            case FEBRUARY_13:
            case FEBRUARY_14:
                return true;
            default:
                return false;
        }
    }

    boolean hasTitleScreen() {
        return this != JANUARY_30 && !hasPortableCrafting() && usesCursorStack();
    }

    boolean hasLimbSwing() {
        return this != JANUARY_30 && !hasPortableCrafting() && usesCursorStack();
    }

    boolean hasItemDamage() {
        return this != JANUARY_30 && !hasPortableCrafting() && usesCursorStack();
    }

    boolean usesBooleanItemUse() {
        return hasPortableCrafting() || !usesCursorStack();
    }

    boolean usesCursorStack() {
        return !usesIndexedInventory() && this != JANUARY_24_2310 && this != JANUARY_25;
    }

    boolean usesIndexedInventory() {
        return earlyClassic() || this == JANUARY_10 || usesPrototypeStacks();
    }

    boolean usesPrototypeStacks() {
        return this == JANUARY_04_2258 || hasAppletGenerator();
    }

    boolean hasAppletGenerator() {
        return this == DECEMBER_31_2255 || hasCreativePicker();
    }

    boolean hasCreativePicker() {
        return this == DECEMBER_23_1459;
    }

    int inventoryExtraSlots() {
        return hasPortableCrafting() || !usesCursorStack() ? 4 : 9;
    }

    boolean hasPortableCrafting() {
        return this == JANUARY_28_2304 || this == JANUARY_29_1452;
    }

    boolean hasControllerStarterHouse() {
        return ordinal() >= JANUARY_24_2310.ordinal() && ordinal() <= FEBRUARY_12_1622.ordinal();
    }

    boolean usesFebruary01Engine() {
        return !usesCursorStack() || hasPortableCrafting() || this == JANUARY_30 || this == JANUARY_31_2244 || this == FEBRUARY_01_0025 || this == FEBRUARY_01_2227;
    }

    boolean usesFebruary02Engine() {
        return usesFebruary01Engine() || this == FEBRUARY_02_2330;
    }

    boolean usesEarlyFebruaryEngine() {
        return usesFebruary02Engine() || this == FEBRUARY_06_2103 || this == FEBRUARY_07_1101 || this == FEBRUARY_07_1703;
    }

    int maxWorldTheme() {
        return usesEarlyFebruaryEngine() ? 1 : 3;
    }

    boolean hasShearing() {
        return !earlyClassic() && !usesEarlyFebruaryEngine();
    }

    boolean hasEntityFire() {
        return infdevEntities() || ordinal() >= JANUARY_30.ordinal() && ordinal() <= FEBRUARY_23.ordinal();
    }

    boolean hasDaylightCycle() {
        return infdev() ? infdevDayLength() > 0 : !earlyClassic() && !usesEarlyFebruaryEngine();
    }

    boolean infdevEntities() {
        return this == INFDEV_20100316 || this == INFDEV_20100320 || infdevUsesNewWorldSetter();
    }

    boolean infdevUsesNewWorldSetter() {
        return this == INFDEV_20100321_1857 || this == INFDEV_20100325_1640 || infdevAlphaSave();
    }

    boolean infdevUsesMarch20Generator() { return this == INFDEV_20100320 || this == INFDEV_20100321_1857; }

    int infdevDayLength() {
        return infdevEntities() ? 24000 : this == INFDEV_20100313 ? 12000 : 0;
    }

    static BuildProfile earlySaveProfile(int magic) {
        for (BuildProfile profile : values()) {
            if (!profile.earlyClassic() && profile.usesIndexedInventory() && profile.saveMagic == magic) return profile;
        }
        return null;
    }

    static boolean isWrappedIndevSave(int magic) {
        for (BuildProfile profile : values()) {
            if (!profile.infdev() && !profile.usesIndexedInventory() && profile.saveMagic == magic) return true;
        }
        return false;
    }

    String defaultSave() {
        if (infdevAlphaSave()) return "world";
        if (infdev()) return "world.infdev";
        return usesIndexedInventory() ? "world.dat" : "world.mclevel";
    }

    boolean infdevAlphaSave() { return this == INFDEV_20100327 || this == INFDEV_20100330_1611 || infdevApril() || infdevEarlyJune(); }

    boolean infdevApril() { return infdevEarlyApril() || this == INFDEV_20100415 || this == INFDEV_20100420; }

    boolean infdevEarlyApril() { return this == INFDEV_20100413_1953 || this == INFDEV_20100414; }

    boolean infdevEarlyJune() { return id.startsWith("inf-201006") || alpha(); }

    boolean hasLateJuneLayout() {
        return this == INFDEV_20100630_1340 || this == INFDEV_20100630_1835 || alpha();
    }

    boolean infdevMinecartRiding() {
        return infdevEarlyJune() && ordinal() >= INFDEV_20100625_1917.ordinal();
    }

    boolean infdevNaturalSpawning() {
        // April 13 and 14 have a spawner, but the native mobs lack the constructors it tries to call.
        return this == INFDEV_20100415 || this == INFDEV_20100420 || infdevEarlyJune();
    }

    static String mclevelName(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".mclevel")) return name;
        return (lower.endsWith(".dat") ? name.substring(0, name.length() - 4) : name) + ".mclevel";
    }

    String legacySave() {
        return this == FEBRUARY_23 ? "indev-world-v04.dat" : "indev-world-" + id + ".dat";
    }

    private static BuildProfile readBuild() {
        try (InputStream input = BuildProfile.class.getResourceAsStream("/indevmp-build.txt")) {
            if (input == null) return FEBRUARY_23;
            String id = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8)).readLine();
            for (BuildProfile build : values()) if (build.id.equals(id)) return build;
            throw new IllegalStateException("Unsupported IndevMP build " + id);
        } catch (IOException exception) {
            throw new IllegalStateException("Reading IndevMP build", exception);
        }
    }
}


