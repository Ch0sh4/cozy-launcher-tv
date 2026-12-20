package de.cozy.launcher

import java.util.Calendar

/** Greeting by time of day, nationwide German holidays, Japanese word of the day. All offline. */
object Extras {

    fun greeting(now: Calendar): String {
        val h = now.get(Calendar.HOUR_OF_DAY)
        return when (h) {
            in 5..9 -> "おはよう · Guten Morgen"
            in 10..17 -> "こんにちは · Guten Tag"
            in 18..21 -> "こんばんは · Guten Abend"
            else -> "おやすみ · Gute Nacht"
        }
    }

    // ---------- holidays (nationwide, Germany) ----------

    private fun easter(year: Int): Calendar {
        // Anonymous Gregorian algorithm
        val a = year % 19; val b = year / 100; val c = year % 100
        val d = b / 4; val e = b % 4; val f = (b + 8) / 25; val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30; val i = c / 4; val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31; val day = ((h + l - 7 * m + 114) % 31) + 1
        return Calendar.getInstance().apply { clear(); set(year, month - 1, day) }
    }

    fun holiday(date: Calendar): String? {
        val y = date.get(Calendar.YEAR)
        val m = date.get(Calendar.MONTH) + 1
        val d = date.get(Calendar.DAY_OF_MONTH)
        when (m * 100 + d) {
            101 -> return "Neujahr"
            501 -> return "Tag der Arbeit"
            1003 -> return "Tag der Deutschen Einheit"
            1225 -> return "1. Weihnachtstag"
            1226 -> return "2. Weihnachtstag"
        }
        val e = easter(y)
        val doy = date.get(Calendar.DAY_OF_YEAR)
        val diff = doy - e.get(Calendar.DAY_OF_YEAR)
        return when (diff) {
            -2 -> "Karfreitag"
            1 -> "Ostermontag"
            39 -> "Christi Himmelfahrt"
            50 -> "Pfingstmontag"
            else -> null
        }
    }

    /** "Heute: …" or "Morgen: …", or null. */
    fun holidayLine(now: Calendar): String? {
        holiday(now)?.let { return "祝日 · Heute: $it" }
        val t = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        holiday(t)?.let { return "祝日 · Morgen: $it" }
        return null
    }

    // ---------- word of the day ----------

    /** Kanji|Romaji|Deutsch. 366 friendly everyday words, one per day of the year. */
    private val WORDS = """
桜|sakura|Kirschblüte
月|tsuki|Mond
空|sora|Himmel
海|umi|Meer
山|yama|Berg
川|kawa|Fluss
雨|ame|Regen
雪|yuki|Schnee
風|kaze|Wind
花|hana|Blume
星|hoshi|Stern
光|hikari|Licht
森|mori|Wald
木|ki|Baum
石|ishi|Stein
火|hi|Feuer
水|mizu|Wasser
雲|kumo|Wolke
虹|niji|Regenbogen
霧|kiri|Nebel
朝|asa|Morgen
夜|yoru|Nacht
昼|hiru|Mittag
夕方|yūgata|Abend
春|haru|Frühling
夏|natsu|Sommer
秋|aki|Herbst
冬|fuyu|Winter
太陽|taiyō|Sonne
湖|mizuumi|See
島|shima|Insel
庭|niwa|Garten
道|michi|Weg
橋|hashi|Brücke
家|ie|Haus
部屋|heya|Zimmer
窓|mado|Fenster
扉|tobira|Tür
屋根|yane|Dach
町|machi|Stadt
村|mura|Dorf
寺|tera|Tempel
神社|jinja|Schrein
鳥居|torii|Schreintor
畳|tatami|Tatami-Matte
茶|cha|Tee
抹茶|matcha|Matcha
ご飯|gohan|Reis, Mahlzeit
お米|okome|Reis
味噌|miso|Miso
豆腐|tōfu|Tofu
魚|sakana|Fisch
野菜|yasai|Gemüse
果物|kudamono|Obst
林檎|ringo|Apfel
蜜柑|mikan|Mandarine
苺|ichigo|Erdbeere
桃|momo|Pfirsich
栗|kuri|Kastanie
柚子|yuzu|Yuzu
餅|mochi|Reiskuchen
団子|dango|Reisklößchen
饅頭|manjū|gefülltes Küchlein
弁当|bentō|Lunchbox
箸|hashi|Essstäbchen
茶碗|chawan|Teeschale
急須|kyūsu|Teekanne
湯|yu|heißes Wasser
温泉|onsen|heiße Quelle
風呂|furo|Bad
布団|futon|Futon
枕|makura|Kopfkissen
毛布|mōfu|Decke
炬燵|kotatsu|Heiztisch
着物|kimono|Kimono
浴衣|yukata|Sommerkimono
下駄|geta|Holzsandalen
傘|kasa|Schirm
扇子|sensu|Fächer
提灯|chōchin|Papierlaterne
風鈴|fūrin|Windspiel
花火|hanabi|Feuerwerk
祭り|matsuri|Fest
盆踊り|bon odori|Bon-Tanz
花見|hanami|Blütenschau
月見|tsukimi|Mondschau
紅葉|kōyō|Herbstlaub
雪見|yukimi|Schneeschau
初日の出|hatsuhinode|erster Sonnenaufgang
お正月|oshōgatsu|Neujahr
年賀状|nengajō|Neujahrskarte
鏡餅|kagami mochi|Neujahrs-Reiskuchen
門松|kadomatsu|Neujahrsschmuck
お守り|omamori|Glücksbringer
おみくじ|omikuji|Orakelzettel
絵馬|ema|Wunschtafel
鈴|suzu|Glöckchen
鐘|kane|Glocke
猫|neko|Katze
犬|inu|Hund
兎|usagi|Hase
狐|kitsune|Fuchs
狸|tanuki|Marderhund
熊|kuma|Bär
鹿|shika|Hirsch
猿|saru|Affe
馬|uma|Pferd
牛|ushi|Rind
羊|hitsuji|Schaf
鶴|tsuru|Kranich
亀|kame|Schildkröte
蛙|kaeru|Frosch
蝶|chō|Schmetterling
蛍|hotaru|Glühwürmchen
蜻蛉|tonbo|Libelle
蝉|semi|Zikade
鈴虫|suzumushi|Glockengrille
金魚|kingyo|Goldfisch
鯉|koi|Karpfen
雀|suzume|Spatz
燕|tsubame|Schwalbe
鶯|uguisu|Buschsänger
梟|fukurō|Eule
鳩|hato|Taube
白鳥|hakuchō|Schwan
竹|take|Bambus
松|matsu|Kiefer
梅|ume|Pflaume
菊|kiku|Chrysantheme
蓮|hasu|Lotus
藤|fuji|Glyzinie
椿|tsubaki|Kamelie
紫陽花|ajisai|Hortensie
向日葵|himawari|Sonnenblume
朝顔|asagao|Prunkwinde
苔|koke|Moos
葉|ha|Blatt
種|tane|Samen
芽|me|Knospe
根|ne|Wurzel
枝|eda|Zweig
草|kusa|Gras
実|mi|Frucht
心|kokoro|Herz, Seele
愛|ai|Liebe
夢|yume|Traum
希望|kibō|Hoffnung
笑顔|egao|Lächeln
友達|tomodachi|Freund
家族|kazoku|Familie
仲間|nakama|Gefährten
絆|kizuna|Verbundenheit
縁|en|Schicksalsband
感謝|kansha|Dankbarkeit
優しさ|yasashisa|Freundlichkeit
勇気|yūki|Mut
元気|genki|Lebensfreude
幸せ|shiawase|Glück
平和|heiwa|Frieden
静か|shizuka|still
穏やか|odayaka|sanft, ruhig
和|wa|Harmonie
間|ma|Raum, Pause
侘寂|wabi-sabi|Schönheit des Unvollkommenen
木漏れ日|komorebi|Sonnenlicht durch Blätter
生き甲斐|ikigai|Lebenssinn
一期一会|ichigo ichie|einmalige Begegnung
物の哀れ|mono no aware|Wehmut des Vergänglichen
森林浴|shinrin-yoku|Waldbaden
金継ぎ|kintsugi|Goldreparatur
改善|kaizen|stete Verbesserung
頑張って|ganbatte|Gib dein Bestes
お疲れ様|otsukaresama|Danke für die Mühe
いただきます|itadakimasu|Guten Appetit
ご馳走様|gochisōsama|Danke für das Essen
ありがとう|arigatō|Danke
どうぞ|dōzo|Bitte sehr
すみません|sumimasen|Entschuldigung
大丈夫|daijōbu|alles in Ordnung
ゆっくり|yukkuri|langsam, gemütlich
のんびり|nonbiri|entspannt
ほっこり|hokkori|wohlig warm ums Herz
ぽかぽか|pokapoka|mollig warm
ふわふわ|fuwafuwa|flauschig
きらきら|kirakira|funkelnd
しとしと|shitoshito|leiser Nieselregen
さらさら|sarasara|plätschernd, raschelnd
ひらひら|hirahira|flatternd
にこにこ|nikoniko|lächelnd
わくわく|wakuwaku|aufgeregt vor Freude
すやすや|suyasuya|friedlich schlafend
本|hon|Buch
手紙|tegami|Brief
筆|fude|Pinsel
墨|sumi|Tusche
紙|kami|Papier
折り紙|origami|Papierfalten
書道|shodō|Kalligraphie
俳句|haiku|Haiku
歌|uta|Lied
音楽|ongaku|Musik
音|oto|Klang
声|koe|Stimme
言葉|kotoba|Wort
物語|monogatari|Erzählung
絵|e|Bild
色|iro|Farbe
赤|aka|Rot
青|ao|Blau
緑|midori|Grün
白|shiro|Weiß
黒|kuro|Schwarz
金|kin|Gold
銀|gin|Silber
紫|murasaki|Violett
藍|ai|Indigo
桃色|momoiro|Rosa
茜色|akane-iro|Abendrot
空色|sorairo|Himmelblau
若葉|wakaba|junges Laub
新緑|shinryoku|frisches Grün
夕焼け|yūyake|Abendrot
朝焼け|asayake|Morgenrot
月光|gekkō|Mondlicht
星空|hoshizora|Sternenhimmel
天の川|amanogawa|Milchstraße
流れ星|nagareboshi|Sternschnuppe
満月|mangetsu|Vollmond
三日月|mikazuki|Mondsichel
初雪|hatsuyuki|erster Schnee
小春日和|koharu-biyori|Altweibersommer
梅雨|tsuyu|Regenzeit
夕立|yūdachi|Sommerschauer
台風|taifū|Taifun
雷|kaminari|Donner
霜|shimo|Frost
氷|kōri|Eis
露|tsuyu|Tau
波|nami|Welle
浜|hama|Strand
砂|suna|Sand
貝|kai|Muschel
船|fune|Boot
港|minato|Hafen
灯台|tōdai|Leuchtturm
滝|taki|Wasserfall
泉|izumi|Quelle
池|ike|Teich
田んぼ|tanbo|Reisfeld
畑|hatake|Feld
丘|oka|Hügel
谷|tani|Tal
峠|tōge|Bergpass
野原|nohara|Wiese
旅|tabi|Reise
散歩|sanpo|Spaziergang
休み|yasumi|Pause, Ferien
週末|shūmatsu|Wochenende
今日|kyō|heute
明日|ashita|morgen
昨日|kinō|gestern
今|ima|jetzt
時間|jikan|Zeit
季節|kisetsu|Jahreszeit
一日|ichinichi|ein Tag
一年|ichinen|ein Jahr
未来|mirai|Zukunft
思い出|omoide|Erinnerung
始まり|hajimari|Anfang
終わり|owari|Ende
約束|yakusoku|Versprechen
贈り物|okurimono|Geschenk
お土産|omiyage|Mitbringsel
お茶会|ochakai|Teezeremonie
茶室|chashitsu|Teeraum
盆栽|bonsai|Bonsai
生け花|ikebana|Blumenstecken
庭園|teien|Landschaftsgarten
枯山水|karesansui|Steingarten
灯籠|tōrō|Steinlaterne
縁側|engawa|Veranda
障子|shōji|Papierschiebetür
襖|fusuma|Schiebetür
暖簾|noren|Türvorhang
囲炉裏|irori|Feuerstelle
蝋燭|rōsoku|Kerze
炭|sumi|Holzkohle
薪|maki|Brennholz
湯気|yuge|Dampf
香り|kaori|Duft
お香|okō|Räucherwerk
味|aji|Geschmack
甘い|amai|süß
温かい|atatakai|warm
涼しい|suzushii|kühl
寒い|samui|kalt
暑い|atsui|heiß
明るい|akarui|hell
優しい|yasashii|freundlich
美しい|utsukushii|schön
可愛い|kawaii|niedlich
楽しい|tanoshii|fröhlich
嬉しい|ureshii|froh
懐かしい|natsukashii|vertraut, nostalgisch
眠い|nemui|müde
美味しい|oishii|lecker
大切|taisetsu|wichtig, kostbar
自然|shizen|Natur
世界|sekai|Welt
宇宙|uchū|Weltall
地球|chikyū|Erde
命|inochi|Leben
息|iki|Atem
呼吸|kokyū|Atmung
休息|kyūsoku|Erholung
眠り|nemuri|Schlaf
瞑想|meisō|Meditation
禅|zen|Zen
座禅|zazen|Sitzmeditation
集中|shūchū|Konzentration
目標|mokuhyō|Ziel
努力|doryoku|Mühe, Fleiß
成長|seichō|Wachstum
挑戦|chōsen|Herausforderung
学び|manabi|Lernen
先生|sensei|Lehrer
生徒|seito|Schüler
学校|gakkō|Schule
仕事|shigoto|Arbeit
料理|ryōri|Kochen
掃除|sōji|Aufräumen
買い物|kaimono|Einkaufen
映画|eiga|Film
写真|shashin|Foto
遊び|asobi|Spiel
笑い|warai|Lachen
涙|namida|Träne
手|te|Hand
目|me|Auge
耳|mimi|Ohr
顔|kao|Gesicht
足|ashi|Fuß
体|karada|Körper
健康|kenkō|Gesundheit
力|chikara|Kraft
気持ち|kimochi|Gefühl
安心|anshin|Geborgenheit
自由|jiyū|Freiheit
挨拶|aisatsu|Gruß
お祝い|oiwai|Feier
乾杯|kanpai|Prost
誕生日|tanjōbi|Geburtstag
記念日|kinenbi|Jahrestag
雛祭り|hinamatsuri|Puppenfest
七夕|tanabata|Sternenfest
節分|setsubun|Frühlingsbeginn-Fest
お盆|obon|Ahnenfest
大晦日|ōmisoka|Silvester
除夜の鐘|joya no kane|Silvesterglocken
年越し蕎麦|toshikoshi soba|Silvester-Nudeln
蕎麦|soba|Buchweizennudeln
饂飩|udon|Udon
寿司|sushi|Sushi
天ぷら|tenpura|Tempura
お握り|onigiri|Reisball
焼き芋|yakiimo|Ofensüßkartoffel
鍋|nabe|Eintopf
お汁粉|oshiruko|süße Bohnensuppe
甘酒|amazake|süßer Reistrunk
和菓子|wagashi|japanische Süßigkeit
羊羹|yōkan|Bohnengelee
煎餅|senbei|Reiscracker
金平糖|konpeitō|Zuckersterne
""".trim().lines().map { it.split('|') }.filter { it.size == 3 }

    fun wordOfDay(now: Calendar): String {
        val w = WORDS[(now.get(Calendar.DAY_OF_YEAR) - 1 + now.get(Calendar.YEAR) * 7) % WORDS.size]
        return "今日の言葉 · ${w[0]} (${w[1]}) · ${w[2]}"
    }

    /** Compact form for the footer: 今日の言葉 · 饂飩 udon · Udon */
    fun wordShort(now: Calendar): String {
        val w = WORDS[(now.get(Calendar.DAY_OF_YEAR) - 1 + now.get(Calendar.YEAR) * 7) % WORDS.size]
        return "今日の言葉 · ${w[0]} ${w[1]} · ${w[2]}"
    }

    fun wordCount() = WORDS.size
}
