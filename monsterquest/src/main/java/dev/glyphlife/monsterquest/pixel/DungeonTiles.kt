package dev.glyphlife.monsterquest.pixel

/**
 * Dungeon floor/wall rendering with generated-art tile textures.
 * Textures are 128x128 (a 2x2-cell period) produced by image
 * generation and pixelized locally; edges are finished in code:
 * wall cells get a light rim on sides facing open floor, floor
 * cells get a soft shadow under neighbouring walls, and walls
 * are multiplied toward red as [redT] (depth) grows.
 */
object DungeonTiles {

    const val CELL = 64
    private const val TEX = 128
    private const val ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ+/"

    private val FLOOR_COLORS = intArrayOf(-15132388, -14472146, -13488334, -14539738, -13285573, -14010059, -12632507, -11118243, -11710118, -11973802, -12498857, -12499629, -13288375, -13025457, -12959149, -12828073, -12959664, -13089970, -12828077, -12893355, -12696489, -12828075, -12762281, -12762284)
    private val FLOOR_ROWS = arrayOf(
        "01222213102222222223233222224500022222222323254512222312222222063322222430032222222222345435222232222222336312222243303222222232",
        "278888825698888888850377886640223888888886097455a88b067888888863377896620223988888882088455988c0678888888432778b6613635788898893",
        "28deddf528dgedggggeh027ieeb98162cjeeecgeee08kghelegg198deeeeeek327ede98b322cjeeeeeemc37jkemedeh37adeeeegfh097genb86261ieeedcjdk2",
        "28ekjek22agnllllniej128emmckc16aeejmecnjkd08knmkmlld399iljjjmmk128ejjjm53hajmmllnliac38jjmmffmd37ajjjjmkjf36aekedj518kiimmhckjk5",
        "28emljk529gllllllllg13lljlcid12kegcdccnkc138kilmmlec29aejjjkcca13kenekgc12ijlmjejjmc137jmmmmnmd37aejllmcdf32kejddnc36kjdddccagc1",
        "28ejm9h4c9ejlllllljd223111315333ckdcccbdc10callllmec299ejjlkc1j102511531333dkdgkmjcc13cellmnnmh37aejjik22m332111351331kfcccckcc3",
        "18jj9dc26belljejjejd1679b9699b43266251c666252gmllnic299ellidc2g5679b8669b42266255c266232mmllljc27ajjjikc2f397996689423c662116662",
        "18a8c5c229eiiieieejd127kaac99ad1b92164989b38iedimji5599ejjlj26c167a8dcakac1a9214h9986584niaaaa517aejjje29e278kadc8ak55a635467986",
        "34ac1ck22kmmkmmmmekc198eln5c8accfj167dcafc078kdddjc564bljejgcae169accjeejcdmj2b8ajemc3444c25cc504aejjjc6ac378ejc5a8ecefc288cgaf1",
        "02314cc55cccccccc5c13679a444b8999967922c9c397899d441289999a67ab226ccliejjjjmlc8jelekc34cc5515113694hkb979c3979h44488998n67c22ba2",
        "0032226312300332441325hfnjjjljjjmf279imjkd347ejmk11k25eaad188kd24hfejljjjjjke27almnkc187ejkj12m14kaac17aac24jlljljjjjlkc67jmmljc",
        "07788962b87777777874534milllllljjf399ellkc522ekk205c2015c21bcc2214kijjllljjje14mnmnac52cjkk10523015c15c55221hfjjjjljjjkc57jmlljc",
        "27ajc6bhgjeeeeeeeeef13cfilllllljjm349ejjkc32692c55522365544144443cmnlllmljjjl35kjmjkc32692c64522265445544441ejljjllljjmc18kkllm5",
        "2nc1cgacdmjjlljjmknkc15afjjjjljjjl16fnjeld0779397hba127mamk646b555kljjlmjjjne26fnmimc077n3779ka367fkmk44bj555aejllllljkc27jmmlk5",
        "3666amkidjjlljjjmjjk5548emjjjjjlle29jmmmkd37ff27afea53kjlnjjfffc548ljllmlljjd29jnkmac37ed27jflk11njmnjffmf55baejljjjjjkc69jmkka5",
        "27aacemcdjjmjeddmkkc137kjmjljjjjlf1ckmgcc227mm28llek238kejjjlek537almmmmmjjjj3ckmdcc147lg28eklk117mmmjljnk157ejjjjjjjjmc1nmmccc3",
        "28did5gbdmmmmidccgcc127ekjjjjjjjle2bfmgcc628fm28fjea127ejjjjjik127ekmlmmmjjjg2afkdcdc58fd28emla367ekjllljk3b8ejjjjjjjekc6almccb2",
        "28emkdn9cemmljjkc1ch339jllljjlmia527ekmkal15mm27fjek128ejjjljek119jlmllmmmja167ekjmac35kd28ejja368emjlljjm32aejljjjjjke38ajkkka5",
        "27elid9bcdlikkmnja13305kkliillmkdc27aclknd38kk2bmlea528elljjjek501kkllieemkd227kcmjkc38fe29ella168ejjlljjj30ckmleeeemmc167nckjj5",
        "27mkec96cckadchkaak53015dakkkakc1c36935jad08ai3dkjkg158ejjjjjjk5015dakkkkk51c36b34jac08ac3fkmkd168ejjljjjj305cjakmkke15238c1haa1",
        "3c111031112131451111100001111110030003033003c354dde1348ejjmmmga500001111130030003033001535cggd1368emmjjega3000311111303300333130",
        "0324425123024444222322262200266636666445003001450035428ejlmmkc510262200666636666442002005410034268emmmmjc50026610166622666444200",
        "2888877b628888888882007788367788c8888888941479548944228dnmmmjk200778836788a28888888a43474548944368emllmjm301787638887b67888888h5",
        "68deeglmc27deeeeeeea127deh59kgdj2degdeedlg09afn9aak4228ekmmjmm1027deh59keej2geggdedkc37kfa9kak4368emlllkj3098df448eeec5jdedgedk5",
        "28enjjekc28injjjkmla128gad58kjjm5nkmjllljd08knmljlj8127emlmkjc8228gac57kmkm5mmllljeac37jkfijeka368emllldc706agk548emkccknjjjjij5",
        "c8djljekc18ejjlmikka127mk368ekjk2ckljjlljd08alnlmmjk518enlkc377128fn068emmk2dkljllekc37jjjjmmik328emmkd177369kc08kllmd2fmjljjim5",
        "c8ccklikc18ejllkc2cc028c5568eknkc1klmjjlmc08kljjlmnk448ekla127m128cc568ellk55anjjjekc37ejjlmmnk448emnk568j36a5c29almme1ckijjjlm1",
        "28acckkk557imlmnk21a328c2568ekmlkccammjjjg0bajjjmmmb448emk268ga128c1c68elljk5dalljekc08kjjmmnmb498ekf199ea06a2528almnke5mkljjjk5",
        "05c535e515bakkkkcfh4327c3c2ammkka23cekkma201cimfkkk551dkac579kg32753c2kmmjma11cemkmm105ckjfkkk551kkk517kac0673156kjmmkk31cmmmkd3",
        "00003031333303130033303001301111105113333033303133303233000313330300300330003533000003333110330120030303313030030333311353100003",
        "36454445562226666662236961149666623056b66430bc32b999632666666622326b51666666233466664339512b99922266666642236b43496b6b6101499699",
        "479559c5ca167a8898950678a647a888822559898h578g43cccd506898899a106788h47a888922158898417ai43cccg107899888b3377a74879888b225488886",
        "6al14hg8cc548deeeefc068e2c67eele53773cfejc57a533666b4069deeegfc068djd68eeld517k3hlgmc47d1316666109mgeeeef509ac2c9aeijc127c3neel1",
        "68j56acdcb168ejllmkk22ad2231cadd66151ajmkc27kg347aaa8368ejllljk168emi31caccbc515allac47fc087aaa909aijljjje3cac2335ekccb251calmk5",
        "48f26acgea168ejlljnk22acgg2dccb78kd13akfkd36ma149deej068ejlllek168eke2dccb88lc33ammkc3gjk19agljd08aejlljjj3ckmkc2icc889ec02ammk5",
        "69g16gdmim168ejllllk12ajmd67787kejkj33222236kk148emmk068elllljk128ekd67787eemad0311223gjk349emkg08aejlljje3ckjkc87777ejjac012222",
        "68k516gmjk168djjlljk15kefg5ac8aikmjj36787937kk15nmmmk068ejlllik128eke5ac7kjmjmg06797637jm34aemkg08aejjjjje3cklkccm67ekmlkc37787c",
        "68j236cgik168emjlmjm15kifd5d68jkkkkm27aekd37kk11hlilk068gjjllik1c8gkc5c68jkkkac27amac37jk15kilkg08almlljje1ckimchcb9mkkmac67jjm5",
        "68c97232df148ekmmmnk11aak5422eeeeld139amac09aa51kkkak068fjjmlek128ka5422ddedic02bddl508ak15kaaac08akkmllml3caae5426jeeejc028kka1",
        "55hkdccc5511dkjmmmla102510222333330001c4c30051115225106bcgknmlk10251322211333000003000351115555308gceknmmm005511222133300005c620",
        "32hhh666hb554knmmmnm52666466777879622254322244879666411525dklim13466446777776693487622244876666515225immke1266644777798622254536",
        "38ehh6dnaa148enmmlik547888678998889d44449c37788a8888i15hac5aiek147888968a9998896789823779998888c35ma5cajnf39788867988998a6445482",
        "34mkehnmem147jkkkmkk369ckd2beeeeeeej45dkmc37jeeeeggef14agkcckmh328cjd6beeeggeehbfeem537dgeeegejd37kgkcckkc09icmc6feeeeegmh55kmk1",
        "014ch5cddd51bgddccib068ccccckllljlnf14kikc37kjjljjllm12kakc54l5028c5c5dkjllljlffmkmk537jnjjlnkke0caka45hi109a5cc5ejjjjmnkc1amjk1",
        "00154335223232230331068jcckijlllllmf27aikc38kejljjjim30112354c5328jccaimjmlllljjiega537emlllmmkg001123445139ae5jkjjjjjmnac67emk1",
        "36654699996239799996368ei2gjlllllmgc27aimc37kejjjljjj1006555222028jgcmkmmmllllljc6cm537jmmllmmmd20345522233bamcckjjlmmmmdc67emk1",
        "47a5hbhkaac688aaaaab268gkc5mjllllml557kimc08aljjjjmjm1688hc5410028gkc5immmllllmjk986007jmmmmljke3988cc55303balj2cmjlmmmkd147emk1",
        "28ejacciie21cfiiieek168ellcijlllljk417aimc08kljjjegmd02aekknkfc028gjjcdmmmmlllmmjee8637emmljegnc09aekknad209ajmgcmjlmmmmk557emk1",
        "28eladcccc048ekmmmik368ellmlllllmmnk39aikc37mljjmc11304alnnllia128ejjkkmmmmlllmmljlk527jmmkjc11009knnjmfkk39ajlmkmjjmmmjkc17jmk1",
        "28ena5cajg047ekmmmnk11blillllljlllkl39aikd08klkc1aajc098emjjlik128enlllmmmmllllljjlac37llkc59kkc37almmmmnl35kmjjjjjmmjijac17emk1",
        "28emd5emdd547ekmmllk11blilllllemd5jf17kikc08kik15kima368ejjllik328elllmmmmmlljlljjmf438lkk1cmlkl38almmmmnl35bfjjjjjllmccac47emk1",
        "28gkc1cccg559ekmjlkg368glllllllle11234fmkd08klj31jmik35aejllimi328enllmmllllllllljmg527eij35klke0hkjkmmjkc39aejjjjjlemc3234hfik1",
        "27kj54c9ne13lkigkkf4568ellllljlled8955cka2088mcc55akd03kgcgmme4528gllllljlljllljjljk537ad5c1caac01aedekke459aejjljjmjjdn7655dag3",
        "33511512251511221310568elllllljjjjme143000331131103003131311310528gllllllllljjjjjljkc13510130300333112113349aelllllmljjjkc240300",
        "151155566635978799845caellljjlllllke123300355115526620597879984528ekmlljjjjjljjlllmj455515554662048787b89446ailllllljjlikc223003",
        "27anbcf8aa147aeekbdb55filllljjllllmf329dac077hkkka88a347kjjabc9548ekmmljljljjllllek55277gaka888c377jjeacf45ckijlllljjllikc06bek3",
        "67ka9ccggm468gkkmfka15killjlljjllllk067emg378kkkgcdda469emmmmka128emmlljllljjllmmikc5278aakgddib28klmnjman3ckejjjmljlllikc07ajk5",
        "1dccc55c66268gmmmcc202killjjljjjllll05memg02ccc211222268immlcc5368ekllljlllllllmmlke53cc55c1122228almkd5c10ckemmmmmjlllikc0njjk1",
        "3269bcdjc2368glkcc9605killmejllllljl35kemg022996dke13068emkc296028ejjljllmmmllmmmlme5326996ekc3308ajmk26920cklmkmnmllllekc3nmmk1",
        "3879acccd8228elj58a825killdamllllljg04memd3678aajicn7368ekm27a8228ejlljlmmmmmmmmnmh443678aamc58808ajacc7a83ckjkgikmllljea13kfmk1",
        "28eeecccim148dmdccek15king28elllllml04klmg39adiijgcmm368elg6cek128ejjljjmmllmmmmmmn4138aeeemcckd08alec6cmg1cklkc6almjjjia20amjk5",
        "68emjccgim548jd6851k15kild28elieijg50cknl458kiiejmila368kc6851k127elmfjjjlliijllljm4337ejjellime08ka59k1ck3ckikc9aeleeimc33kmjc4",
        "28kakc4cea114k55ac6415akaj28aaaaaa1335hah559akkkmeaae354k25a5643278nh44hkaakkaaaaaaa108kkkaljaac044f15j2b43cakac68kaakac333hka55",
        "35115131550031333333501112015111110035111301112213111003330303350245333155551111151100112213311300333030313011510211111300151230",
        "33222214230022222123203233233221312312112223155312232032122223020021225410032211222322355531213201222212332032322311211220221222",
        "277889b25621878887780277806788777762788883097c558779067778777762377886b23223877777772078554877c097878877862977c37787777729787760",
        "27eee98g562cjdeeeeda318dk148deeeefc98deedc08kfhelegf378deeeeejb027ede88b362cfeeeeedkc37fkheeejc37aeeeeedkc0baee37kgeeeee57eeedg1",
        "28emjkkc1h8enmljlllk33aik148ennjekccaaaaad08kijmjjjf398ekkkmkkk128emkkmc3bajknjjjliac38jjjjjjkc37knkjjlkme26fkd08kejlllm5aaaaaa2",
        "3iddccdc22ajnkkilikc01kia128ejljjkc221333308allljljj398ekmlkcca13kfkkmnd12kmnkmeelnc137jmjjjjmc37klmmlmcne26fkg09aellllm52133310",
        "00333331110caeeaakcc21kia328emmmekc232226102jmillljm398emmlk53m100303333300cadeakkcc30cfkljjjkd37klmllk12j26fkg08aileelf22322253",
        "279b984694036631152662kik52almmjjkc177887n033ikllmmk178emlikc0m1279b99668203663112266331kklllkc27klmmla11m36mmh3baileijk14778882",
        "27aaaaagac3h8305488725aia11klmmjdkc58leeec37gnclkmkg388emlim3bk197a9aa99ac0b93044887657djckmlkc37klmjkd38e3caje3cmellega5hadeel5",
        "29dieebcj1cak0678jek13cme53cakka5ccbaemjkd08ajdcckme34aellkd28k599deeeegj5cam0b78mjmc17fjdcdkkc14mjmjac68e11cmc33fkkke1e58ejllm1",
        "28eljjac55mkj27agjek100300300033000h9eljkd38ajkn5ee564mjjnjc7ek268ejllljjjmme27aemnac27mmad5acc4hmjjkc67ek1000030000000038jjllm5",
        "3blilla444lle27ailjm5169966664445548aemjkc347elkm51j255nkk168em54bjjllljjjlke27ajmjkc388emkg12e25ckkl19amd266996b664h55447elllj5",
        "04feeea4calll16mljjm197aa89999988h58aglikc12djmdd10003311327jmc214feillllllke16mjjekc52lmjec30003311367ek2277a99a999979547eeeim1",
        "0cflfmkcmfjmk15knljm149deeggeeeefacc8kkkkc22213cc1533265244b12263hmeilllljjmf35kejekc12233621233665246611267jggdddgeeekk59akmkm2",
        "35eddcccjelmf16fnmlk168ejljlllllemc2215522296267848778888877868c55kjjlllljjke16fljekc076397b6888888887796828ailjjjjjjjek22155222",
        "048iniccmilmec9ekkkk55hfejjlllllimc069998227627aefeggeeedeeka985548ejlljjjjkd28lnjjac17267elfgggeeeeenaa8a24mlljljlljjik10699962",
        "28ajjaccmjlkj16kmgcc13ckejjlllllikc078kaad27k299ljlllljjjjjeeim137kejjjjjllkj36mndcd147d28kjejljljjjjjeele55dmjjlelljlma327aaaa2",
        "67ejekc5cjmkj2bfkdc615ejjjllllllmh308jiejd14mj67ellllllljjmaakk527emjjjjllmme2blmdcc219fdb8ejjllllljjjkkke24elllljlljmk5028dllm5",
        "19eeeac5hjnk127ekkka12aejllllljjjh108mnjjd34kj67lllllllljea8gc2429enmjjjjllk167ekmmac3bmd68emllllljje99d554bjellllljjlkc028emmk2",
        "05jjekccmlkd127jdiij31kellllllllekc09fllme38kj28llllllllljgcb92405kkieeeilkg127kdlej537jd69ekllllljjfcc9622cmelllljjjjja338ejlm5",
        "05cgkkhcmmc1c36k1cka01killllllllekc24fllmg39kk22aillllljjlmma892015iakkkkac1c3981cka537ei3caljjljjlllmka863ckellllljljim14nlljm5",
        "00315551cc003000331102killllllljekc57fnljg39kdc68dllllljjllieem100031111510030033011007cg59aejljjjjllleeej1ckellllljllif14ailjm5",
        "02cccc5226626226441002klllllllljekc57ljjme08dec2bajlllllljllljm502222222366262224420037ck22akejjlmljljjjje3ckmjjjljjljem14fljjk5",
        "3778997c67788888888h22g5gmlllljjekcc8ellmd09ae29998mejjllljiiek13777887267788888888a638kg69989elmmlljjjjnl26ccnljjjjjjjj28jljjj5",
        "278jjje36dbaeeeeeeed14cjadekmmkkjac2kkkkkj068597a268kfmmmjjnlme3279eeef36cbkeeleeeel50ba278b198fmkkkmjjjkc55cjkfmmkmmmmk1gkkkkk5",
        "39cccd50263cegdddgc3203dc5hdddcccd10cccccc02a1cj2c9444hegeeeee1238dccd50263dgdddcce123cm19d2c944hejegeelc2202d2hdcccdcdc01dcccc1",
        "00000315530030033304430000100000035333333230300333003330000000030000031221003000000023330033330330330000032100013000003153333322",
        "19788b644h988888888444778885778887522977964003215403450333333350187989944488988888740133213433223211205551147788h478887b22677766",
        "279fm896aammkkkkkmac377amkkc7ajjjf229ajma636778459d4432778777781278jj8888ajmjjkmkja850277944554287habb7774387ajag97mkmac268ffab2",
        "28djeebcdeliieeiiek107aeieekieiiim168geije077admka21157aeeeeggm528dneddddeeeeiiielee5087eekfmfb28emf167glh098djelmeeeejc38fejim1",
        "28eljjacdjlllllllia138ejllllljllek148ellmd39jlmicd1057kejjljkm4448gfeennlleellllllekc07jileeemc18kd59aemkh09kejjljjlljkc38jmljn1",
        "28gljjacdjlllllllia137ellleillllik168ellmd09kefg5513baejllfd5h4568eleellllllllllllik508ellljjf138acb9mdnag09aejjljjlljmc38mmljm1",
        "28gjljacdjjllllljia137elikcbaillik349ellmg09kejjkm138ejjlemc151568ejllmelllllljlllmac07lllllim517m68enc44459ailec9ekmlkc37mmjjm1",
        "28eljfd4cejjjlllikc338ellllmmlllfc048ellmd09mejjjj338ejjjjekn55348eljjcaellllljllkc1308elllllje1859almkh5539alllemmmjmi137mmmjm1",
        "28ejlf645cjjjjllkd6538ellljlmllji1189elljd088ejejc037emjjjlmmac168ejlj28ejjlljmjmgc250ijjjlljje1098jjmnkk409almjjlmmjkc357fmjjk1",
        "28ejifc4cjlljjljfg7c38enliimmljjfe349gllmd0795kjekc08lmljjlmjkc568gjjj19llljmmmkjb78i0gmllljjjd1069emllkf439ajmikflmmjk537fmjjk1",
        "28ejem25ejlljjjmc99538glfb5dkejjik368ellmd044dnjmk538jmjljjmkm4468ejjj1gmllmmjkk2baec0gmllljjjg18688ekaec409aim45mmmmfkc37mmmmk1",
        "28emekc5gmmmeek50lk537glmj54mejlik368ejjjd0046cknc527eleiemlfc5528eljm1dmlmmjja20jekc0dmlljljjg188698dcg7809aek45hmmmjkc07mmmmk1",
        "28lmej25gmmlmk221ga538elk445emjlek368ejlmg0026ekc6238aaaaac1555228emmj1gklllkk2c1lmjc0djjjjlfmg17a2362b8ad09ale445kjjjkc08mmmlk1",
        "28elmd12ellkd119g1k537enf445fmllek168elik5222200003012111551555268ejkc0ckiejd118c1iac0ijjlllmkd57726cb8ijl09alg455kjjjkc08fmnmd1",
        "0b8kad11gkac30jmk13109aek445hakkkj068emkn32662225666222222313122398kac0cakkc30kjk32c10ckijejmnf1481859aefb328je444bkmmkc07mkjk23",
        "005551331c53028cg10501mmke5555edj502keej502626878jjm888888229h13005113031110068ce001101dkkkkkac1440439a8h420ckk4554cedd00cfekc30",
        "2011213322212232130300000030144cc6200213303277jgejjeedggdmg68jf23012122122216232100030355ccccc00415536c8646000000054ccc230123330",
        "497899898888792789123069bbb677778796622625367ejjjjljjljjjkdc8jm227778887888879278h3920341135453001333331522329bbbb77778866222614",
        "278hcgjjedeeea2bd55c0777aaaaankjeda9925ah428kejjjjljjljjjjjecda3278eegegggeeea2bh327c0677745454268de327be50277aaaakkkedjaag24a44",
        "28djcejejjjjimc2a555379keeeeejijjjeem16kmn39aejjddmjjjjljjljc13028djjjllnnjjlkc5a538c37llfkkd25079jk35mmke098eeeggeejjjjejc2kjk5",
        "28gddejjjjljlmd1kc2338djjljjljjjjjjlm222k438aejmcbaejjjlljjeke5568gjllljlljmjkc1ac25338jmmnme5h19kikd1aeji0baijllljjjjjjjmc22dj5",
        "29cccejjjjljjea1262238ejjjjjjjlllljlm2303329kejmc99ejlllmmjjfe4448gjjlllllmmjja32622238jjjmljd559am8917a8909aijjlljjjjjjjmd30333",
        "28lbcejjjjlejkc277c22aejljljjllllmmlk127ic38kejmcgailllmmmmn6mc568ejjllllllnkk5677mb228jjllljmh39ac26129960calmjjjjjjjjjjmd088d2",
        "28ekcgjejemkc596cc520c8elljjllllmmmna3c8ke38keekc1alllmmmkg5445568gmjjjljjmac586ccdc338jjmmljjg09ada8bc992069emmljjjjjjjekc3aak5",
        "3bjicgjejfcccdad261303b8elljllljjjmlk35mld38allmc6klmlllmmje45441amlljjjmmccci9c2661138eljjjjmd38kjjejaaad318aekljjjljjjemc3elk1",
        "01eadlkjdd97ajejk8b038168fmmmmjjjeljk35kig38aekjc7enlliinlelmd5401eakkkmcd98ajlma879007ejjjjjkd19bmjmjilkd57c98ljmjjmmjeekc3klk1",
        "02215cccca7aillleek11ad32cedgggdgkakc34kac27aam51akkkakkkkkkk9c33231ccc1279jljjjiegk53bfijljjkd325hkfkajk20ac3cddddgddlkkl51nkk1",
        "3332423ciceilllljik51522003333333cc1045cc226cc3354ccccccccccch513332623c9kejljjlllekc34bjjjjjjj0044c2cc1303323033333331cc3345c22",
        "206886ccc4jjjllljek543323145031155330260322033125455333333532306308788kmeejjmlllliekc34cfgggged004451333332032354303314133063026",
        "3221ccaa99lllllllek5447795419777777790327239778785506777777778663221jeejjjjmmlllllekc003303033306714f878720677455577877777203993",
        "26723mjilelllllllek5479efa1478jeeelek137kd077aejfh5078ejeeefffd326721ajjjjjlljllllekc014513152308kgjjeeejc077ek4377jeeeeejd068f1",
        "279721ijjlllllljlik148ekkf088emkmmmja1bafd09kejjlkd38mjjjjldc200c78723jjjjllllllljeac445a89889547kjjjjjjjd39aia517lljmkmnkc17ek5",
        "c8da72ckejllllljjik157emke09ajmmmnkai0bafd09aejjlnd09aljjli5295168da725aellllljljjekc55hkeleef548ajjjjjjjg38aia537ekmmmmka538ek5",
        "c8ekh95cjllmmmlllla127emke09almmjmd5309ajd37kelllmd09kljjjjkmmc068jea72cmlllmmljjlekc1bdlmmnnk518aljmmmljg38aea517ekmmkmc1017ek1",
        "c8eacc61clmmmmmllla127emme39almlkc32109amd57milmmkd08kijjjjeeek1c8eke9b2ailjlmnljjlkc37jmmmmnkf14fmmmmmlkd37kek517eknkm115037ek1",
        "c8eacck12gmkmjllnik228emje09ajkkdcgac0bajd17akkkkld0bkillllljek148ekjjk02ammkmlleeikc37jmmmjfkc57mnmmmmlme47mea537ekkjcdka137ek1",
        "68dagje15cmgejkkkka127enme0c8ggcc9jln19ajl0cl15hdag3cmnlllllejd148dmaad305mgekkkkkkac079fjmb44147kjmmmljmc47kia509adgciaikc17ek1",
        "278a2c51551135ccccc039mmme0322c1kjkka12akc0003515c326mmmmjjjmac0577ncc10301135cccccc00c5had551354mkmmkmmk104kjac05261cajkag3bkb1",
        "03230003530000000003001113303111551110311030005550220111111111320320000010000000000000001530133421111111102231130031315111332130",
    )

    private val WALL_COLORS = intArrayOf(-14410974, -10328222, -5395546, -6250596, -7368819, -10592671, -11841207, -13028040, -7697527, -7105391, -8947337, -6711147, -12106935, -12763078, -7500405, -9671826, -7237234, -7895162, -13686482, -8223870, -10922406, -7434612, -8618118, -9342349)
    private val WALL_ROWS = arrayOf(
        "012332222333333324561778933a7333bb3333acdda3ebbc7dfg3bhbb3ebbf1i7bh88aje8h850k23lg3bbf6d6a333bbb3b271239eci165g233333332332332f0",
        "7b9ee338g9jhhh4b99j16i5e8jamdhhh99h899ehc6l8hh8m6k32bhg8ajmj3h6078h8888jmem6im3e88hggl6694b98h99hhgcmmj8e1i65mb9bghhhh88hb9hhgbd",
        "iah4489hm49ghhhheelkdi5g8jmf7nhh888hh4bbd6hjhegmcf348h8ejhehe86078j8mmejj881ifb8ee88hhcc334hh8lehhm71mj8g1idk8gg8hhhggemj4h8hha7",
        "in88444h849gh8g4hhek7i5jh8hfi188jjg8884hdceah8ma6fbej898geel8nc07jfhe8e48e857n3n1jgh8j7c84e88gjj88ni5j8hj1i7k8h8498849ejh4g488ni",
        "i1m9elgjjgeegjng8hl5ci5jhjm171glglae4e48cc4g98amk1bl9nn88ggha6k07hjl4llh8gh5cfga5agj9j7684l4ealglgn75mmhj1ickg889aj9le4jjgeegm1i",
        "i5feggggahgeehjg8em57058eanki5je88h8e48ac7ajmmgf61jjjaj9jmmnfkkdiah4h84ljaa1c5ah8jhjeaicnh4e8h88ehfiknaelf075meeghhllg8a8g4gef17",
        "d11fjhhnn8ljnnhh9mfkdi5man16i6nanahafmjn7ifafkj1c655fnmn1151k66dingeeh8jnnn1761m4mnhjmidnmmnahnnnnkid1nnj5i6kfmgh8nnje8aahhjf11d",
        "d1mn511fkkffff1fann66d6mff566k1nnnff11nn6dk55kkkkcckk66cc6ccd660i6nnn5f1fff6dd61fmajj5d6nn1fnammafk665ffak766nfnf1fffff11ff5nm16",
        "dnm1k55k5ik55k5551666i75115kdnkkkn1k5kkcddk66c6kkc6ck51amjhjn6700ickkkk66kkk566kkkkkk67d6kkkk51115m6k5511di6661515k55551kk5k1mfd",
        "0dfahhhjmf6dc5faafk66i05nna15mjfa9nnmac615h38511fajfk6j223bben7007nj8h4g966mn5aanm9b3mk6075nj4naf5f5fan1c00655fa5kk1cd6jg9hhf1d0",
        "01bm3b333mf06223333h6im24m23b3hhki62b6a2jbb3350789jhdk329933l9a0732m42b39jfddg2n62jebb3bk06g4h967822b33bm7059j3b3333n05b22339j10",
        "7bm43493ban0a2b932l9j7gbe9lbg8bn5013e94elee8b10m8jnhdk332bb9e9n0c3g9b8b8bjf7734ggleeee8bk04hjnad53399234b579a938b2b83k133b328mjd",
        "74hg94933ak0m22blg8jailb84geegl8f053hjll444e9k0a8jgm7k322glghaj072bh9ee4llm77bgj84lll4l960eh8lf75322ggghhk7hhg9lh3bhnc13229ggh1i",
        "7jjglejb9mk0n23eel8na799eeee9mhln0kbha94l4l9lc0n9g8f76bb4l448jn0d28leeghm4jd78gm89llle98c0j998f7k92blegjm5djjgeea844a75b2bllgjfi",
        "7bll4g4g9f1ia3ell4lgecnhl44gam4jk0k949njglgmjd0k9jnn7138lllll9hi7jhglghfhl177849hngl4lfm70f9jnf75b9e4gll91cbe4llgllaad539444lgmi",
        "7bl4gjh8b1f78hage8l4hd6kfnnjjnnf606njgjh48gjk70k9a5nd5ba84lle4jiik5nfnjnnnki7n9gejg8ega6i0fbn5f75bnhg8el91c384gahg4fjk52jj9g44g7",
        "7g4lhh8jean0ff8gjag4ai77k15511kci0d6fh84f5fkc70cff1f7kaaggmj4gaiidc515k15c707cne88hkff6c70cff11i6af9gahg4k7948hehj48bkk8n4jmggni",
        "ifehjghaemf01jgeg4985i67iiiiiii0007c5k551fkdc700cff50kahgll8gh50id0iiiiii000ic55k55f1cdci00kff60cah94gl9jcinlhj9hal8965hmjh8gmk0",
        "ikael8jehan0kamengjh5i6mffff11f5c00c6dcc66dddi66ckkc06nnh8jgjjki07nhmnnaf5d00dkcccckcddd76dc6k70cfnejaljmc0cnle8ag48bkkajhjgjjki",
        "061hmn8aja50k1ebajafk0ifhblh994nfi000000000i0d6i000006ff3gnbafk0ij22322293mc0000000000i066000000dff38nhffc0iknn5hnjak75n5gjjnnk0",
        "0c5fm5h1f5d061n5kkkkii0d5555ff5kfi0d15kkkkkk5n1kkkk707kaj1555kdic23eb99be88k0i5555555551a1k55ki076fn55k5c0i071f5mff570ckflnff5ci",
        "06k551f16770dd7ddddi0idiiiiiiiiii073232232233333332f76iiiiii0d6dc24llg8mghhk0j2332232233333333kd60i0iiiii07667ck66ki000d6cc66did",
        "0d67777d6i0000ii77700061mjjjmnnam0c2b88ge9b98888888n6ddkfa15k6i0c384gahllg4c0324h4lgb34888888hn6di7nnkk770i66diiiii000i1d0iiiidi",
        "0d1155cc66i00kh9bbbf005222223bb330c344leb3bg44gg4448dcbb23339hk07g8l4elg4ljd033ell4339g44glll4hddnb2233gf00633993b3b7066id333kd0",
        "0122223aaahiim2b44ge6im98888emeeh7c38l4444bllgmhgl4e7523298legmi78k5eel498fd0bge44ge99l4lnele4jd6gb2bee4bk0f322339b2ai7dih23bb10",
        "if33e9bmkkn7ib3e44e4h7n4hg9g48lgn7cbelhh1j4eg4he948a75bble4j89miiehfjj9ej8fc0fg488nfglg9lj4g48f7a32984gegf7fa34gljfeac0in29e8gni",
        "ifmmnjghkkn7d344eh4gj75ahnme9mm4n77844mhnjgejegej9nf7528444jehfiinaahgmn1nfc0f94hjjaggej4ghmga17fbb848je9fiffnfa8g4enc00m38g49ai",
        "0661fnmjkc6753l44nj8n7766f1nann56di1l44ag4lejl48m9nfd53begg49nkii566511ff5k70cng9am9lgejg4jmg1f7f2e4g8fej5iddkf1fnnfk70i3b4aj8ni",
        "d6dkfffn667i634lghhfkd6ddk5555kcd0icng4h4gl4el9hfnffdk439haggj176661ddkkk6ci076h98hg444he9jfa1f7fbe444egf676id55555kc767bg4845ki",
        "167dccckid06194llggjf76600iiiiii00i6fjjjjh99fnjha11fccn2b8j4gjki6d0770iiiii00c5nhahmg9e1njjf51f759beglegm576i0iiiiii071799lg9h1i",
        "1d1hjjmn56fcim3eeel85iimjjmjnnaf50ic61ajffnnf1515k1f7c9b9e449h6i6djgeeeelmnc065knmn5nnf115ff1f5ikj398l49m60cmjjmjnmnfd0ifae8g81i",
        "0k228lhhff3nifgla4gj5i12223b22b3b5i6ck61156k6kc6ccc7ikbbjkf8hjk0i42239b23b3j7dckck556k66kcccc77iij291aehaci8223bb2233h70c1nf9m1i",
        "0m3jhhmfkm9lckne4hm15i8298eeemg34mi6ccccccc777777676dk2348en1fk0d2988eljj34ec76dccccc77777776767i3bg44n1fc7334e8e8m3b460dknjj51i",
        "73hahaa5knha7k1jbm11kimn4ll4laeejf0d66ccci7dccdc7616ic8mm49n1160cjn9llgjmghm7i66cccci7ccddcid66diaamg9fk5dcjm94l48ab8mc0ik111kki",
        "djnhmnnf5kgeicfnnfk570ha4eele9mabni66iiiia8h8hh33b3f00615fn15ki0c4agee4ggflg7d67ii07j9333339c00di6f5ff15k0cea9eelg9n89c00dcc6cii",
        "7ajmaaan1589707d7d777ia948a4le889m7d071ge32333322bb3k0idd777d7007gg9jj9llhebc7i07cm92b9bbb2234ed0icd777c7dd9g9jmglehebc0ddiii0d1",
        "inmaghnmff497idcdd706dc9j8l449g49j00i1493b33blg9ge83f0ddddd70i61ingjl4l99gl9d000kmbbb3333bbb9b3b00dddd7ii1if9jlll99gebc7168gndd6",
        "in11ejjnff48i69jhjn6iikjmhglg34l9n0ifamlegggh4gl44ebk7b9jh8mfdddin8meee99egg70i1aj44hb9gj84ee8lbikgjjjj1dii1jallebbe44c66a8neh66",
        "65a88e9nkf9aifmf1k517ica94998aggg107njjlbgebhg944glbkk4fafknh666ikngeb98e4ef707j8mghm4g839e44lgh7man11kf6iikhbeb9jj9gjc0kbjajh8d",
        "16h94gem1f8fd6fmf551kic11e9glmnha67dffge9glglellgmmb5dm5jf51knk70k6f9j8ggef6d07fng4b44bhll44eegmd5fam1515c0kkn499han81cikhgg4je7",
        "165ah4hn51567camffk150ckkn888en16ci7fme4he4e99l4g88bkinh8jff1nk00k51n1n8hh5cd07fmll8e4l9gllgaj45661mnf16fc0kckml8ghf1cc07mlfjgmi",
        "61dkna56666i7ckf1155iii6k5115cck6707ma8gahgbja998ljmki51555k5kc00i515115c6k7i07jaelaeglmh9g8emm56cc11151k00ikk1ffkc6kcii7cmaff5i",
        "0d666kcdd7k7iiiiiiiii1707iiiii777007f1jggeh3jfmmnnmmk0iiiiiii700000iiiiii7cdd67nfh9g8lbffjmfnamki7iiiii7i760iiiiiii77i0dd0ick6id",
        "07diiidc6kd1i7555kk76677c5555k0iidi7fffmmn1nn5k55556d000i0i6i00d071555551ii61d7ffajjnnam5kf11nn600k55k5k766idk5555c0dcfaa16000d1",
        "i6d7kg8h336dk3232223n7cg222322f6666icccccc7i00iiiid6idhb9gb3b8g6ib22222225i7000766kcd777ii7i7id11f223222b57f32223225dm22222jha16",
        "id1fm22jb2f0n248e8b3bca33488838i0d700000000cfnnnnnm6019b3b33232d72eee8g9hh00005kk6i7000i5555kk7d6h2e8eg33jcg338e8e2mi62bm3333216",
        "06394ngjj2a0f9lm84e5m6n1a44mj9mifaaannnmk01jh3333bediagjb4848e277388eemlg4c0f9232bf6d00n223222hiim9hm4gm5acm1h4em8gmik2hj9ne8bb6",
        "ihmhhfam93fd94lhg985gcmnn9gee9m922bb99323cjhkj84mmgd529l4lgmheb7i4lnageeln6c22b29gakk7f3blh8432e7age899afhcg1jgghle36k39jafh8n3d",
        "7g4g4ah4j8kchllgjj4e8c1geemhggab2mm48lb93c19llemegj052e4jegaj9ai0n9hjbjhh1dc3gb2ljl4j7m3bbeg8m337ng48m849ndhllhj44lh6cej4ha494e7",
        "7lla4glgfkccn84e5f99mik4ghfhg95a44ge48me9c5g48jjlj10k38gf1gnj9n0in88m1fmfk7c93bl8jggh7fbmjglgg48i59gj5j995ing4mkjgen67kkgl44aeg7",
        "imgfmglb5kc7k8gemjel8dfhj4h4ebckheegjf1fack1h8hgj11im2ggnmg8ha9701nnfk116d0cb2e449mhh75a1fg9llmfik9lhm849n7jmheahgek7ckkbelj14mi",
        "inelgjfafki7cfe4jjj9h71g8gjm9j7c5fahfff117c5nnnnnfkih2gjhgl44l9diic7dcdd7i0c39e444el8dkfffn8nfk6i6agjja89f7meh4j8lfcdi1fafjg8ea7",
        "i5ajja5kkdid65nml9j8m758hh9haf6idkkkkkkkci777d777d77a3bjjgelgh8d6i000000000cb9lg4gmhbk7kkkkkkk67d61a4gjje17nea44mn166ic5k5ajja5i",
        "0i77ccc6di66df11nafnci7fnnaf1fc0i00000ii00dmamana17in3994eee48a7d5hjjjjjja0dbbame4j8lc0iii000000i6f1naaffd0dffna11fdd6iccccc77i0",
        "000077776616i7dc7777000i7777c7iii777d6661052b3jgjb50n38ee49lghnidm33bbbbb3f7b98h1e4gm76666dd7777ii7dd777i000i777cc7i6n6d77770000",
        "0ik522222222lk706k6c700c66k70cj2222222kd6i5age8b8gf0n38l4hag4lgi7fmb8el48bfibejgll9l5iid7k2222222ac0ikk6ci0ic6kk0i6j222222221k70",
        "0fb22322bbbbb2173233m0cb332a7233bb332b3h6icff8gl9j5ifb84ghagl447i658l4hn9mci9eagegnf17i6gb333bbbb32dk233bk0f3322c62bbbbb223229f0",
        "in9323398bb8hbk6hmelj75g8hja7hl83b8l333360caj4faelk01bghhggg49jii16jbmhhgn6ihbhhf8jj1i0f2b3be833e8g7fjj84f7m48mh5cbhe3b8g32239ai",
        "in3jl94elggllgc6ljg9h75bg8ja7mg4jhge493bc0cjhg48m460f38mmggjegniin1nmajh11k0cjjj998jni0133g4lg8ml4h7fhhgbfim94jekdll49gll49gh3ni",
        "ingheeel48jlgh76jglan75aj98f71glmjgleelhc0c11ammmnc0f9fj9ghknafi0ckkcc1fk567i1mmmmf1ki05jlell4hjegn7189ha57na8ghk7jglj84leeehgai",
        "ingg4449mjg44hdcnmjha75jhmj171g498ag4l4hc0dk1fkc5f70k15fnnf5fk5700iiii77776605f6c1156i05hgl4laeg44n75mmhh1inhhmak7jglgjm9444ggai",
        "i11jl8888888hnd751m9j759lf16i5me8h88e9hfc07c611556ii761f1fkckci0053bbbgggb96i7155fkcci0knj98h8888m1ic1f891ia9j11d7fj8h88888ehff7",
        "i1kfa511aa51fk776f5af7kaf15d7cff5nmf5nf17iiii7i77id11d7i7777dii0d223b39bg928i07iii77iiic1fmffjf5ffc77k5fa57fa516776f15nmf1knfk1i",
        "0c11fk5555kk5716kfkf1icnk51d16c5k5556kf5i66ckck00i0d66dkkkcdd670d2g8eg8ml8gfi07kkkcd01d711k555565kd1d51kn6i5fkfkd17kk61555kf51c0",
        "0i77dd7iiiii076d07cc700cc7iidd0iiiii7cdi6dj3222f1ddjnmm22223166i738l4mjm4e9f0il232235d6di77iiiiii0d6ii7cci0icd70i6d0iiiii7cd77i0",
        "id0i55amammmmhjhmfcc000ickajjjjmammmj5ccd63b89hbm0m22bb99bmg2ad07be4gj89l4hk0a2bh4b227dicf1mmmmmmjjjjmkc70007cfmjjhjmamamacci07i",
        "idia8322222bbbbb3b8fc0i5mb33bbbb222322a5i6444elj6k223894nh8h2b607ggg8e9jm9jkia3lgle49mi78b223223b3bbb39m570d1hb3bbbb322232b5n7di",
        "0i14839934eeee48jeefkic1jghhlg8l4eb3e3l95c4jhgbmcf3ehhllllgeg9k078mgmm9lel45if3jm84ggmi18434b3lel844hjgjfcikf8lh844ell439g388fi0",
        "076j98jl4e4j8jj4al4jki7fggjjemej4llghjl9kcgj8hfac13ej89l44lglfc07hfegg44g9h6if3kc44jgm7kjghjglllj4mhhm4gncicmglm4jj8hgl44m89h670",
        "0ik5jlahh9gjljngg89jd775be49hn4mg9ljhm9a7da9ghnac534bfnggg9hnc6i7h944llghmakikjf18gmg1i6j9jjhe94m9aj9geb17i7abeg9mmeh99jha88fki0",
        "0idd1h9ffajafjblmgm56idkfljjbema8an1j9m17ifnhf9k7cmnnfjbjaaf6c6dia94gg98f1fkickhbnj8560cfa98fna8na8bhjgfkcic5n9m8bhamhaffgef6di0",
        "6di6k5k5f1f55ffff1cc6iccckfffff1f111k5f56d75fk5c0c155111k666cidii1hjhaan1f170ic5mhhhmkidf15k1f1n51fffn5ccciccc1ffff11f1f5k5k6d76",
        "16di777dcccccc77d7776d0777dc7dccc6ccd7c7d1iiiiii7iiiii0000000i000i7ccddddcci00icccccci6iccddccccccc7dd77c1ii777ccdccccccc777id61",
        "d66ccc7iii0iii7cccdid707cc77dci06600i7ick66d00iii7ii70i7ddd77i00007cd77dc0i160iiiic7d66d0000i7iii0idddc7i600ccc7i77000ii7dccdd6d",
        "0dh9333ga160d82233bf70c3be2b32n66d5m1dmb33335007nehk67j3233bh1000f28339235616km1dmb3333mi005a91676h2333l6i05bl3bhebk00d1b233bjd0",
        "ijhmblb33am0n22433ggni93hmb399em7723jfbjhel9giihbnmh7n2243344h50d2bjhbbg9hfi733jnbahee9bk0fbefb6cb2bg3b4l6d2mj9e33e460kb23bbhjn0",
        "74jb3gb23nn0m2b33349ai43lbl4444f7d3hg9eggllllicbaha5dh33b33llgf0c3b9389ebhfd73e49eg4l489k0gmmhjd1333b33ebkd3j3b8b3jmk7k32333lhmi",
        "7jjgll8b3nc0j22be4eaa7gb884el8le779gajgl4449j0cb89mk7j32beegmnn0d3e8geel8g8779gahgelllgec08llef75323elgjm5cgjgghmb9fk7k333gl9j1i",
        "dghgl48b9a10f2be44lhm7lblgg4jngm77egh8hll484a07844ak7n3b8le4hja073e4444mjgn778gh884eee8ec0n9gjf7k92gll4h85c384g9lllh17k32b4gghfi",
        "73g44hl9b51ihbhgg9498d5n8hjenmhf77jhgj1gg9hnk07j4ffk79bh44gl4gjiifaejj8njj5i7jhgjnggggffi0fba1f713h8ggg49fc3egja99a117k2bl44498i",
        "7bl4gjhlbfaimmm9hjggj7cc1f1fjf5ki751h9ggnmj5d0iam1f5ijmaghjgegaiic6fffnaf5ki7ka9g94nmjfci01hn1f7k8nh9jh4957g4lhje4jmf7k2jh9gl4e7",
        "ihg8j48a4nn0ff9g8j9lfidic6kcckci07c5nnank56dc00c1ff6if5hg8jgg81i0i7c66d66i007c5annnk1kdc70ikff5icnn9gjhghkif4j89mh9n6dclnehm4gai",
        "i5hehljm8nn05h8e8g8eki66d777777i0i61k6kkfkdcd7di51fii5j8ehg84j6i007cc77d7ii0ic566kkf5cdcidikffc0cnhe8lelmcikfeghjbjfkicjajhh9hk0",
        "i6fe8hjljnn0kfmbaema5i7j89e8b9hfi077777777ddi6177770i51abnlafak00c923333el5i077777777dddd1d777i0cff98a4nac0ckn1ahnf16icajjhgjj60",
        "0c5jhf8nmfk0kn9eaaa5c00knmaamm1f7000000000i076d0000006f4eaanf5d0722b9b33l9e60000000000ii6d00000071a3jnafk7i0i51fn515d0cn5emlnnk0",
        "i6k5mfhffkc0d66cdccc0i07cccccccci06beg99gb44bbg4g9n0idc6ddcccd7dc2bl9g8hghjk0cb9g999944g94eg9hc0676cdccc7dd0iiccccc660c1nbannk7i",
        "0ddd6ccc7i00007d777i006ddd7dddd7ii32993bb23b99b99b8cid0icd7iid6dc2e44jhh4lhd0329g339229b99999b5d6i0dc7iid6id6kddcccd000iccddd77d",
        "0i6667777ii0063333hfi07n333b333ba733leeeb9b4llleeej5id1g32bhjfdidbl4gmh94ead0324eeeb3b4eeeeeehn6i6m3328m5iiij322333b6000000000ii",
        "i5a8h99nkkfi0n23bb9gnicnjaj8lamjf7b9l4lgbbgl4lelle9101bb33bb94ni7hhnmh9lehfd039ell4b39ell8llegj774b3b9b945i5nmm4ejfjm700dhjh8fi0",
        "i5fnfn885k1i0a2bejhlj7k51f1nhmhnki944gghjgg4gjage4l57483b4l4e4miiammehjmfmn7094e4ghjggllen84eem7fbb2gel84fi15f1fjjjj1c0ib2bgg3k0",
        "iddkfnnmkccid39l4ahf577dd1ff1f1cdia9gjh1f9l44ee44hnkdg2bel4mhmnid666k65ffk5c0a94hjf5gll4ll444hf7f224eljh5kidi6ff1ffkcii73glnanfi",
        "11d6kk51c6i7634449ga576didccccc7i06hghjjh4gjj44a8j1k78b8l44j4n5766d67iccc77006mghhjjl48algjmgnf753geleh4nkd1iicccccd7i1db4l49fki",
        "1d766kkk7di66h9lgl4hf7dd77dc7777007f9bnjbe4e444mhm1k7jbgeelg9j5i6didd77777700759bam9elle4lhjh1f75bbl9glgjkid777777777i67h9gg4j5i",
        "dd923b94n1ekinb8je485i7b223333bgk0c5ajlel9g8m8ga1ffki592gkn9gh6i66b2233229e50c5ajll8gg4mh9hffff7cm2bfmg9mc05323b323el1iifaja9m5i",
        "0f2bl8jh1n3lc5jgjeef5ij239e89b9347c656aaffnf1naaffkdic234ajannk0i92bg8ebg334dd6kcam1nnn1naanf1cd7b3gnjm11c722bg8ebg33bc011jmh51i",
        "7b9nhjjfkm8mc51hbjf1kih348l48n33a7ddcc6k5cc7cccccdi6dch8h99n11k0d2b8eegmm3jmcddcc6kk6c7dccccd0d67g8899f55cd2beelgma2em6061fnf55i",
        "74ajhfnfk1jnicfmha55cihn44gllehhjii6d777idc6cccc1ma6i75ffjhn55d0c9jg4gle8m8h7i6d77iiic66c6c6a16d0kffjhf5kic4m9g4leem8hd0id655c70",
        "djfjffnf5k897ikkkk667ihmg8m4egmm9id6did61n333322222g1idkkkkkcc00cla9jjgl45hb776di761f923322222b6075kkkk6c0clm9jj4l4nhbc0i7iiiii1",
        "7gjjjanm11e9d00iiii06dfbgej4llgg47ii0ka933b333bbbb93a00iiiiiiiddd344hh4l4he9cdi06ng3333333bbbb2hi0iiiiiii6789ghh4elge9c01d5n6id1",
        "7jheg9maanl97djamm57dicanhge4b4l9i00kneebh3bgjg8eehbn0iamam1dd16in9e4glllge9c00cfhgbh33bjel8e8430cjaamnc7di5ja44eb9ee9c6613b41d1",
        "ia4ajegn5flg71gaaan5i0c1e48m8mggh70cjfn9j8g4ebe44llek0a3jjmhj6ddia4alegjj44h70djfn9j84489gelll4h7a8maaanc0ikaegjjjjg4hdi69h1jlfd",
        "i1h4eggm5flm6kna1kk5cidkn92hjajgak0cnnngbg4bhglllg4hk6m1nf6ffk6di1hge9geelgni0dfang3g8bhg4lllggm7f1an5kfk7i65jb3jjahgnc0k4eg8jg7",
        "iknj8b4n5fhakcnmf1k15ic6kmeme9nnkdicffglhj4elllegjh8605fjmfffnk006fjgbgeleakci711l48j4ell44g8j9f7kfaa11kfci6c5hhm9hfncdichlmebhi",
        "ik51ahjf15n1dcfnffk1c0i551a1nf5kcd0cfje48j4l4lleljhe6iknam5k15k00k61anmg945c70dfne4ej4l444448j9n6cknfff5170c5knf1n15kc70i18anjni",
        "0cf15f1k6c5607cccc6c0007ccccc77cci06jm48mgelhel4b9jnc0dccccd6k700d1f11ff65kci0dmmlea4lleelebb88ndd7ccc667000cccc6c7c6d0dd7k515d0",
        "607cddddd7c70iii7iii71di777i77i00006nfllh49b58ghajmnk000i00i000d00dccccd7dc700dnfe4hl43fa9emjjan0i77i7iiid1iiii7ii7i0006di00ii06",
        "160iiiiiii001eg3229m1613223332k0d677ffm4ehjjmja55knfc0061666ii160iiiiii7700dd0dnfme8aajmma15kfnk052333223f65al2238hf0iiiii000066",
        "6b3333b93aii3232232317a323bg4257k660ck6k6c7iiiiiiid6d0n2b3222326723223bb21id167k666c777iiiii777ddh24gb323j75b2322332idb3bb3332ad",
        "db23323j3260n38el83317ab9hlmj3k700000000000d5555kk617k9l4g3333277233339ggbc0d600000000ickkkk51716mbhaeh9bm75938le8bm0c23j32332m1",
        "72bh88b8j2n0c3b4hhlaf7mhjggjhbk0kaaaafnnk5jb233322nd05hjbg88h92772hhe8g9je60ikffm6006na323222296iag8j44jjj71nehjl93k0c2jh3eeh921",
        "73lel8ael3n0df9l88gaf7agnhl4eb6c223b9932ljbb4hjejj9d7lgg8nl4482773h4gen8g9876fag4470m2b3gbhlg32j7a4llehnej71a48he9fc0c3l4ah4el36",
        "7le4gahle9n0cj4l4eghf7kg845ngb6k2gnehebbbnj8lja888ncc8heg84hje9779ejh48ge8e77f8nf3c0n4bg8ee4hm297ag4mkh89571jgelelj60k9el8al4el7",
        "ih81h4e4nnmddnellgenf7cjhhmjg9ck9lgl44hh4njgej8jg8fc7154j8gma4877eenjg8j451i7n9aa870fhhfn84l9gghi5ggemjh8ki1f8glelac711n4e4h1h87",
        "if46mg4gjm6ic1f48mhkf7knnf44mn7cnmm8la1ffngafffmmffc7f5jje9mh9f00f9hmb8jj51i7f8fcf70d1f15n8gjmjnicaj49fnmk71kjjhlnfc06ajg4gm6eni",
        "7n88g8aahfd7ck1nh1nff7knn5nj1f776k1nn1ff1na55ff11fki061fmffh8ha7iah8hffaf1c07kff5ki6ickffffaf1kci611ja5na5711n1ja15c7df8aa8gl8a7",
        "06fnnnfkcc616cc5n151f7kfk5ff1fkd7cccccccccccccc666i06dckf51nnf6006fnn511kdd67dccc7d1d7ccccccccci6kffff561571155f1ccc116ckfnanfk0",
        "00iiddd7i6616cdk55cc70k151111ndi000000iiii00000000id116777d7dci00id77d777611di00007i00i0ii000000icf1151kci07cc55kdd6116i7cccii00",
        "0000iidccdddi000000ii00iiiii7idk6kkkk16d6dikkkkkkkcc116kk67777i00077776kk611c6kkkkkk606dd61k6kkk67i7iiiii00ii000000idddcccii0000",
        "07ffeh222mnf15551cd6170k1ff60k92222222k07im2222222b9bfn33299jf70071j9b233nab9922222221ii0k222222285idf15kii1676155551fm2228lnf70",
        "ig23322b2333332222ak6ikb333ed33g9b9b394ndi333g99g84jm9g8hg3ben6006j4b3gh8g9ajle999g33j06ag93b9999b2ch33bb5i65n2222333332332332gi",
        "7be884bmag8888l9ele16i1gejnm7hl8338eb33bc0b39h884a1jhe4mj8n8h81001g88n4mj4ehjfnge8hg3m0k333b8e33e8e7aame4fid588h9l88e84aj3488eb7",
        "ingllele8ebbe4le4bb6di5glelaiag4hhgllg3bc0b3a5e4lea19el88lhhegaiiaglhh48e4e95mel4h5a3a0kb34llg8hlgm7f4elg1id6g9g8l4ebbe8l4elegai",
        "ingellgam9l4488gjmgkdi5njghf719e8hhee8e8c0m4feggl4glll4lhgma9n1ii5a9ajg84g4le44l44hf910k8eeeeh8eegn71jgjn5i7k9mjg88leegjmgllegai",
        "ikn9eee8m84gbhngegh5di5glna171eg94aggl4jc0e9gl4jeelll44na9lg4kkiik5gglgmalleleeeh4elbn0kjg4g4n4ggln75ane9fid5hgegnjbllhm8eee9aki",
        "d1km9g9hfh9han9ggjf570588f5d0knmmj4mm4j570a189mng99gg98a9j4eafniif1aegj9me9ggeg4ajg8n50d5jlmmgmmma5id5fh810i5fh449anh9h1h9g9mk1d",
        "d6k61nfffaaf55fn85161dkn55ki675fffafkkf5665knm8ljfnaaaaaafa5kk5iikkk1afaaaaaaffh4jaa56665fkkfnf1f576i65knk766118nf15famfffn16k6d",
        "66a1dcdcccccc6ccc6661di1k5c766ckk66kc76cd6idcckkkkk555555c65kcciicck5cc555555k5k6kccc766c6dc6c666c66dckk1771616ccc66cccc6ccd1a66",
        "766i0000000000000i076i0iiiid61i000000000idi00000iiiiiiiiiiiii7700iiii00iiiiiiiii0000iidi000000000i16diiii00670i0000000000i0ii66d",
    )

    private fun decode(colors: IntArray, rows: Array<String>): IntArray {
        val out = IntArray(TEX * TEX)
        for (y in 0 until TEX) for (x in 0 until TEX) {
            out[y * TEX + x] = colors[ALPHABET.indexOf(rows[y][x])]
        }
        return out
    }

    private val FLOOR_TEX by lazy { decode(FLOOR_COLORS, FLOOR_ROWS) }
    private val WALL_TEX by lazy { decode(WALL_COLORS, WALL_ROWS) }

    private fun blend(argb: Int, r2: Int, g2: Int, b2: Int, t: Float): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val nr = (r + (r2 - r) * t).toInt().coerceIn(0, 255)
        val ng = (g + (g2 - g) * t).toInt().coerceIn(0, 255)
        val nb = (b + (b2 - b) * t).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    private fun shade(argb: Int, f: Float): Int {
        val r = (((argb shr 16) and 0xFF) * f).toInt().coerceIn(0, 255)
        val g = (((argb shr 8) and 0xFF) * f).toInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }


    /** Renders the whole map at [CELL] px per cell. Returns ARGB pixels
     *  of size (gridWidth * CELL) x (gridHeight * CELL), row-major.
     *  Textures are mirror-tiled over a 4x4-cell period so repetition
     *  stays inconspicuous; walls whose cell below is open floor get a
     *  darker stretched "face" along their lower edge for height. */
    fun renderMap(grid: List<String>, redT: Float): IntArray {
        val h = grid.size
        val w = if (h == 0) 0 else grid[0].length
        val outW = w * CELL
        val out = IntArray(outW * h * CELL)
        fun isWall(x: Int, y: Int): Boolean =
            y !in 0 until h || x !in 0 until w || grid[y][x] == '#'
        val rt = redT.coerceIn(0f, 1f)
        fun mirror(v: Int): Int {
            val m = v % 256
            return if (m < TEX) m else 255 - m
        }
        fun redden(c0: Int): Int {
            if (rt <= 0f) return c0
            val r = (((c0 shr 16) and 0xFF) * (1f - 0.50f * rt)).toInt()
            val g = (((c0 shr 8) and 0xFF) * (1f - 0.80f * rt)).toInt()
            val b = ((c0 and 0xFF) * (1f - 0.80f * rt)).toInt()
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        for (gy in 0 until h) {
            for (gx in 0 until w) {
                val cellCh = grid[gy][gx]
                val wall = cellCh == '#'
                val tex = if (wall) WALL_TEX else FLOOR_TEX
                val hash = ((gx * 73856093) xor (gy * 19349663)) and 0x7FFFFFFF
                val varF = if (wall) 1f else when (hash % 6) {
                    0 -> 0.90f
                    1 -> 1.06f
                    else -> 1f
                }
                val face = wall && !isWall(gx, gy + 1)
                val faceTop = CELL - 26
                for (py in 0 until CELL) {
                    for (px in 0 until CELL) {
                        // Walls mirror-tile (their small stones hide the
                        // symmetry); the floor tiles plainly, since its
                        // large cracks made mirror motifs obvious.
                        val tx = if (wall) mirror(gx * CELL + px)
                            else (gx % 2) * CELL + px
                        var c: Int
                        if (face && py >= faceTop) {
                            val fy = (py - faceTop) * CELL / (CELL - faceTop)
                            c = tex[mirror(gy * CELL + fy) * TEX + tx]
                            c = shade(c, 0.68f)
                        } else {
                            val ty = if (wall) mirror(gy * CELL + py)
                                else (gy % 2) * CELL + py
                            c = tex[ty * TEX + tx]
                            if (!wall && varF != 1f) c = shade(c, varF)
                        }
                        if (wall) c = redden(c)
                        out[(gy * CELL + py) * outW + gx * CELL + px] = c
                    }
                }
                if (face) {
                    for (py in faceTop - 2 until faceTop) {
                        for (px in 0 until CELL) {
                            val i = (gy * CELL + py) * outW + gx * CELL + px
                            out[i] = shade(out[i], 0.45f)
                        }
                    }
                }
                if (cellCh == '>') {
                    for (s in 0..2) {
                        val y0 = 8 + s * 18
                        for (py in y0 until y0 + 14) {
                            for (px in 10 until CELL - 10) {
                                val i = (gy * CELL + py) * outW + gx * CELL + px
                                out[i] = shade(out[i], 1f - 0.13f * (s + 1))
                            }
                        }
                        for (px in 10 until CELL - 10) {
                            val i = (gy * CELL + y0) * outW + gx * CELL + px
                            out[i] = blend(out[i], 255, 255, 255, 0.28f)
                        }
                    }
                }
            }
        }
        // Edge finishing.
        for (gy in 0 until h) {
            for (gx in 0 until w) {
                val wall = grid[gy][gx] == '#'
                val face = wall && !isWall(gx, gy + 1)
                for (side in 0..3) {
                    val nx = gx + intArrayOf(0, 0, -1, 1)[side]
                    val ny = gy + intArrayOf(-1, 1, 0, 0)[side]
                    val nWall = isWall(nx, ny)
                    if (wall && !nWall && !(face && side == 1)) {
                        for (d in 0..1) {
                            for (k in 0 until CELL) {
                                val px = when (side) {
                                    2 -> d; 3 -> CELL - 1 - d; else -> k
                                }
                                val py = when (side) {
                                    0 -> d; 1 -> CELL - 1 - d; else -> k
                                }
                                val i = (gy * CELL + py) * outW + gx * CELL + px
                                out[i] = blend(out[i], 255, 255, 255, 0.38f)
                            }
                        }
                    }
                    if (!wall && nWall) {
                        for (d in 0..7) {
                            val f = when {
                                d <= 1 -> 0.50f
                                d <= 4 -> 0.70f
                                else -> 0.88f
                            }
                            for (k in 0 until CELL) {
                                val px = when (side) {
                                    2 -> d; 3 -> CELL - 1 - d; else -> k
                                }
                                val py = when (side) {
                                    0 -> d; 1 -> CELL - 1 - d; else -> k
                                }
                                val i = (gy * CELL + py) * outW + gx * CELL + px
                                out[i] = shade(out[i], f)
                            }
                        }
                    }
                }
            }
        }
        return out
    }
}
