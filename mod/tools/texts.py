"""Texte ab 1.1.0 in Kurzform: Schlüssel|Deutsch|Englisch|Ukrainisch|Russisch. Gelten vor denen in assets.py."""

LINES = """
module.bloom|Bloom|Bloom|Bloom|Bloom
desc.bloom|Helle Stellen strahlen weich in ihre Umgebung: Lampen, Lava, Sonne, Effekte.|Bright spots glow softly into their surroundings: lamps, lava, sun, effects.|Яскраві місця м’яко світяться: лампи, лава, сонце, ефекти.|Яркие места мягко светятся: лампы, лава, солнце, эффекты.
option.bloomfrom|Ab Helligkeit|From brightness|Від яскравості|От яркости
module.healthhearts|Lebensanzeige|Health Indicators|Індикатори здоров’я|Индикаторы здоровья
desc.healthhearts|Herzen über Spielern und Mobs, die du gerade siehst. Nie durch Wände.|Hearts above players and mobs you can see. Never through walls.|Серця над гравцями й мобами, яких ти бачиш. Ніколи крізь стіни.|Сердца над игроками и мобами, которых ты видишь. Никогда сквозь стены.
choice.hhrow|Herzreihe|Row of hearts|Ряд сердець|Ряд сердец
choice.hhcompact|Herz mit Zahl|Heart and number|Серце й число|Сердце и число
option.hurtonly|Nur Verletzte|Only when hurt|Лише поранені|Только раненые
option.sight|Reichweite|Range|Дальність|Дальность
module.elytraskin|Elytra-Designs|Elytra skins|Скіни елітр|Скины элитр
config.count|%s Module|%s modules|Модулів: %s|Модулей: %s
config.rename|Umbenennen|Rename|Перейменувати|Переименовать
config.copy|Kopieren|Copy|Копіювати|Копировать
config.export|Als Datei|Save as file|У файл|В файл
config.delete|Löschen|Delete|Видалити|Удалить
config.lock|Abschließen|Lock|Замкнути|Закрыть на замок
config.lockcopy|Schlüssel kopieren|Copy key|Скопіювати ключ|Копировать ключ
config.unlock|Schloss entfernen|Remove lock|Зняти замок|Снять замок
config.open|Mit Schlüssel öffnen|Open with key|Відкрити ключем|Открыть ключом
config.lockhint|Diese Config ist verschlossen. Gib unten den Schlüssel ein oder kopiere ihn, dann öffnen.|This config is locked. Type the key below or copy it, then open.|Цей конфіг замкнено. Введи ключ нижче або скопіюй його й відкрий.|Этот конфиг закрыт. Введи ключ ниже или скопируй его и открой.
config.key|Schlüssel eingeben …|Type the key …|Введіть ключ …|Введите ключ …
config.locked|Verschlossen, Schlüssel kopiert|Locked, key copied|Замкнено, ключ скопійовано|Закрыто, ключ скопирован
config.keycopied|Schlüssel kopiert|Key copied|Ключ скопійовано|Ключ скопирован
config.unlocked|Schloss entfernt|Lock removed|Замок знято|Замок снят
config.opened|Schlüssel passt, Config geöffnet|Key fits, config opened|Ключ підійшов, конфіг відкрито|Ключ подошёл, конфиг открыт
config.wrongkey|Schlüssel passt nicht|Key does not fit|Ключ не підходить|Ключ не подходит
config.needkey|Verschlossen: erst mit Schlüssel öffnen|Locked: open it with the key first|Замкнено: спершу відкрий ключем|Закрыто: сначала открой ключом
config.sure|Wirklich?|Really?|Точно?|Точно?
desc.elytraskin|Eigenes Aussehen für deine Elytra, nur bei dir. Die Vorschau fliegt mit deinen Flugspuren.|Your own look for your elytra, only for you. The preview flies with your flight trails.|Власний вигляд елітр, лише для тебе. Перегляд летить з твоїми слідами.|Свой вид элитр, только для тебя. Превью летит с твоими следами полёта.
choice.ely_aetheris|Aetheris|Aetheris|Aetheris|Aetheris
choice.ely_noir|Noir|Noir|Нуар|Нуар
choice.ely_angel|Engel|Angel|Ангел|Ангел
choice.ely_phoenix|Phönix|Phoenix|Фенікс|Феникс
choice.ely_sakura|Sakura|Sakura|Сакура|Сакура
choice.ely_raven|Rabe|Raven|Ворон|Ворон
choice.ely_dragon|Drache|Dragon|Дракон|Дракон
choice.ely_void|Leere|Void|Порожнеча|Пустота
choice.ely_frost|Frost|Frost|Іній|Иней
choice.ely_emerald|Smaragd|Emerald|Смарагд|Изумруд
choice.ely_aurora|Polarlicht|Aurora|Полярне сяйво|Северное сияние
choice.ely_galaxy|Galaxie|Galaxy|Галактика|Галактика
choice.ely_mecha|Mecha|Mecha|Меха|Меха
choice.ely_butterfly|Schmetterling|Butterfly|Метелик|Бабочка
module.healthbar|Spielerleiste|Player Bar|Панель гравця|Панель игрока
module.dummy|Fake-Spieler|Fake Player|Фейк-гравець|Фейк-игрок
module.statusbars|Eigene Leisten|Custom Bar|Своя смуга|Своя полоска
module.shader|Bildlook|Image look|Вигляд картинки|Вид картинки
desc.shader|Bildlook: Glas, Kino, Schwarz-Weiß oder kräftig; dazu Kantenglättung.|Image look: glass, cinema, black and white or vivid; plus anti-aliasing.|Вигляд: скло, кіно, ч/б або яскравий; плюс згладжування.|Вид: стекло, кино, ч/б или сочный; плюс сглаживание.
desc.eathelper|Markiert im Inventar und in der Schnellleiste das Essen, das gerade passt: bei Hunger, wenig Leben und kritisch wenig Leben. Farben und Grenzen einstellbar.|Marks the food that fits right now in inventory and hotbar: when hungry, low and critically low on health. Colours and limits are adjustable.|Позначає в інвентарі й панелі їжу, яка зараз потрібна: голод, мало і критично мало здоров’я. Кольори й межі налаштовуються.|Отмечает в инвентаре и хотбаре еду, которая нужна сейчас: голод, мало и критически мало здоровья. Цвета и пороги настраиваются.
option.hunger|Ab Hungerkeulen|From hunger points|Від голоду|От голода
option.gapplehp|Goldapfel ab Leben|Golden apple from health|Золоте яблуко від здоров’я|Золотое яблоко от здоровья
option.egapplehp|Verzauberter Apfel ab Leben|Enchanted apple from health|Зачароване яблуко від здоров’я|Чары-яблоко от здоровья
option.best|Nur das beste Essen|Best food only|Лише найкраща їжа|Только лучшая еда
choice.ehfill|Fläche|Fill|Заливка|Заливка
choice.ehframe|Rahmen|Frame|Рамка|Рамка
choice.ehglow|Leuchten|Glow|Світіння|Свечение
choice.ehdot|Punkt|Dot|Крапка|Точка
desc.nametags|Klare Namensschilder: Privileg, Name, Leben. Nur in der Nähe und nie durch Wände.|Clean name tags: rank, name, health. Only nearby and never through walls.|Чисті таблички: привілей, ім’я, здоров’я. Лише поруч і ніколи крізь стіни.|Чистые таблички: привилегия, имя, здоровье. Только рядом и никогда сквозь стены.
desc.armorfx|Leuchten, Energie, Glanz, Schimmer oder Wellen auf der Rüstung, dazu eine Tönung. Läuft auch mit Shaderpacks.|Glow, energy, glint, shimmer or waves on armour, plus a tint. Works with shader packs too.|Сяйво, енергія, блиск, мерехтіння або хвилі на броні та відтінок. Працює і з шейдерами.|Свечение, энергия, блеск, мерцание или волны на броне и оттенок. Работает и с шейдерами.
desc.birds|Vögel verteilt über den ganzen Himmel: Schwärme ziehen vorbei, einzelne segeln, manche landen in der Nähe.|Birds all over the sky: flocks pass by, single ones glide, some fly low near you.|Птахи по всьому небу: зграї пролітають, поодинокі ширяють.|Птицы по всему небу: стаи пролетают, одиночки парят.
desc.usetracker|Kleine Karten im HUD, wenn sichtbare Spieler ein Totem verlieren, Goldäpfel essen, Tränke trinken oder Perlen werfen.|Small HUD cards when visible players lose a totem, eat golden apples, drink potions or throw pearls.|Картки в HUD, коли видимі гравці втрачають тотем, їдять яблука, п’ють зілля чи кидають перлини.|Карточки в HUD, когда видимые игроки теряют тотем, едят яблоки, пьют зелья или бросают жемчуг.
usetracker.totem|Totem verloren|Totem lost|Тотем втрачено|Тотем потерян
usetracker.gapple|Goldapfel|Golden apple|Золоте яблуко|Золотое яблоко
usetracker.egapple|Verzauberter Goldapfel|Enchanted golden apple|Зачароване яблуко|Зачарованное яблоко
usetracker.potion|Trank|Potion|Зілля|Зелье
usetracker.pearl|Enderperle|Ender pearl|Перлина Енду|Жемчуг Края
option.stay|Anzeigedauer|Display time|Час показу|Время показа
desc.armorwarn|Zeigt schwache Rüstungsteile über der Schnellleiste mit Prozent und Balken.|Shows weak armour pieces above the hotbar with percentage and bar.|Показує слабкі частини броні над панеллю з відсотком і смугою.|Показывает слабые части брони над хотбаром с процентом и полоской.
desc.tnttimer|Feine Anzeige mit Sekunden über gezündetem TNT und der Sprengkreis am Boden.|Fine countdown above lit TNT and the blast circle on the ground.|Тонкий відлік над запаленим TNT і коло вибуху на землі.|Тонкий отсчёт над подожжённым TNT и круг взрыва на земле.
desc.bowcharge|Zeigt am Fadenkreuz, wie weit Bogen oder Armbrust gespannt sind. Sechs Stile.|Shows at the crosshair how far a bow or crossbow is drawn. Six styles.|Показує біля прицілу натяг лука чи арбалета. Шість стилів.|Показывает у прицела натяжение лука или арбалета. Шесть стилей.
choice.bcring|Ring|Ring|Кільце|Кольцо
choice.bcfocus|Fokus|Focus|Фокус|Фокус
choice.bcwings|Schwingen|Wings|Крила|Крылья
choice.bcdots|Punkte|Dots|Крапки|Точки
choice.bcbar|Leiste|Bar|Смуга|Полоса
choice.bcarrow|Pfeil|Arrow|Стріла|Стрела
desc.customfont|Ersetzt die Schrift des Spiels durch die von Aetheris, für jede GUI-Größe scharf gezeichnet.|Replaces the game font with the Aetheris font, drawn sharp for every GUI size.|Замінює шрифт гри шрифтом Aetheris, чіткий для кожного розміру GUI.|Заменяет шрифт игры шрифтом Aetheris, чёткий для каждого размера GUI.
desc.zoom|Weich heranzoomen, solange die Taste gehalten wird. Mausrad ändert die Stufe.|Smooth zoom while the key is held. The mouse wheel changes the level.|Плавне наближення, поки тримаєш клавішу. Коліщатко змінює рівень.|Плавное приближение, пока держишь клавишу. Колесо меняет уровень.
desc.shulker|Zeigt über einer Shulker-Box alle 27 Fächer, solange die Taste gehalten wird.|Shows all 27 slots over a shulker box while the key is held.|Показує всі 27 слотів шалкера, поки тримаєш клавішу.|Показывает все 27 слотов шалкера, пока держишь клавишу.
option.needshift|Nur bei gehaltener Taste|Only while key is held|Лише з клавішею|Только с зажатой клавишей
desc.chathelper|Uhrzeit, Erwähnungen mit Farbe und Ton, Nachricht per Rechtsklick kopieren, Verlauf behalten, Werbung ausblenden.|Time, mentions with colour and sound, copy a message with right click, keep history, hide ads.|Час, згадки з кольором і звуком, копіювання правим кліком, збереження історії, приховання реклами.|Время, упоминания с цветом и звуком, копирование правым кликом, сохранение истории, скрытие рекламы.
option.stamp|Uhrzeit|Time|Час|Время
option.seconds|Mit Sekunden|With seconds|Із секундами|С секундами
option.stampcolor|Farbe der Uhrzeit|Time colour|Колір часу|Цвет времени
option.mention|Eigenen Namen markieren|Mark your name|Позначати твоє ім’я|Отмечать своё имя
option.mentioncolor|Farbe der Markierung|Mark colour|Колір позначки|Цвет отметки
option.copy|Rechtsklick kopiert|Right click copies|Правий клік копіює|Правый клик копирует
option.keep|Verlauf beim Wechsel behalten|Keep history on reconnect|Зберігати історію|Сохранять историю
option.noads|Werbung ausblenden|Hide ads|Ховати рекламу|Скрывать рекламу
chat.copied|Nachricht kopiert|Message copied|Повідомлення скопійовано|Сообщение скопировано
desc.holdmyitems|Hand- und Gegenstands-Animationen der Mod Hold My Items (von sapling, von Modrinth). Wirkt nur, wenn die Mod installiert ist; der Launcher lädt sie dazu. Größe und Lage der Hände sind einstellbar.|Hand and item animations from the mod Hold My Items (by sapling, from Modrinth). Only acts when the mod is installed; the launcher adds it. Hand size and position are adjustable.|Анімації рук і предметів з мода Hold My Items (sapling, Modrinth). Діє лише зі встановленим модом; лаунчер додає його. Розмір і положення рук налаштовуються.|Анимации рук и предметов из мода Hold My Items (sapling, Modrinth). Работает только с установленным модом; лаунчер добавляет его. Размер и положение рук настраиваются.
guard.hmimaybe|Mit eingeschaltetem Hold My Items ohne Wirkung.|No effect while Hold My Items is on.|Не діє з увімкненим Hold My Items.|Не действует с включённым Hold My Items.
module.nea|Not Enough Animations|Not Enough Animations|Not Enough Animations|Not Enough Animations
desc.nea|Echtere Bewegungen aus der Mod Not Enough Animations (von tr7zw, von Modrinth). Der Launcher lädt sie dazu; jede Animation lässt sich hier einzeln schalten.|More natural movement from the mod Not Enough Animations (by tr7zw, from Modrinth). The launcher adds it; every animation can be switched here.|Природніші рухи з мода Not Enough Animations (tr7zw, Modrinth). Лаунчер додає його; кожну анімацію можна вмикати окремо.|Более живые движения из мода Not Enough Animations (tr7zw, Modrinth). Лаунчер добавляет его; каждую анимацию можно включать отдельно.
option.nesmooth|Weichheit|Smoothness|Плавність|Плавность
option.nemap|Karte halten|Holding maps|Тримання карти|Держать карту
option.neeat|Essen und Trinken|Eating and drinking|Їжа й напої|Еда и питьё
option.neladder|Klettern|Climbing|Лазіння|Лазанье
option.necrawl|Kriechen|Crawling|Повзання|Ползание
option.nerow|Rudern|Rowing|Веслування|Гребля
option.nehorse|Reiten|Riding|Верхова їзда|Верховая езда
option.neswap|Gegenstand wechseln|Swapping items|Зміна предмета|Смена предмета
option.neelytra|Elytra-Haltung|Elytra pose|Поза на елітрах|Поза на элитрах
option.nefalling|Fallen|Falling|Падіння|Падение
option.nefreezing|Frieren|Freezing|Замерзання|Замерзание
option.neburning|Brennen|Burning|Горіння|Горение
option.nepetting|Tiere streicheln|Petting animals|Гладити тварин|Гладить животных
option.nehugging|Umarmen|Hugging|Обійми|Объятия
option.nebow|Bogen spannen|Drawing a bow|Натягування лука|Натяжение лука
option.nelantern|Laterne schwingt|Swinging lantern|Ліхтар гойдається|Фонарь качается
option.nesheath|Schwert am Rücken|Sword on the back|Меч на спині|Меч на спине
option.nenaruto|Ninja-Lauf|Ninja run|Біг ніндзя|Бег ниндзя
choice.swsilk|Seide|Silk|Шовк|Шёлк
choice.swglide|Gleiten|Glide|Ковзання|Скольжение
choice.swfeather|Feder|Feather|Пір’їна|Перо
choice.swdrift|Drift|Drift|Дрифт|Дрифт
choice.swarc|Weiter Bogen|Wide arc|Широка дуга|Широкая дуга
choice.swtap|Antippen|Tap|Дотик|Касание
option.posx|Seite|Side|Вбік|В сторону
option.posy|Höhe|Height|Висота|Высота
option.posz|Abstand|Distance|Відстань|Расстояние
option.posscale|Größe|Size|Розмір|Размер
option.posrx|Drehung X|Rotation X|Оберт X|Поворот X
option.posry|Drehung Y|Rotation Y|Оберт Y|Поворот Y
option.posrz|Drehung Z|Rotation Z|Оберт Z|Поворот Z
option.posoff|Auch Nebenhand|Off hand too|І друга рука|И вторая рука
choice.hahologram|Hologramm|Hologram|Голограма|Голограмма
choice.haaurora|Polarlicht|Aurora|Полярне сяйво|Северное сияние
choice.hacrystal|Kristall|Crystal|Кристал|Кристалл
choice.hachrome|Chrom|Chrome|Хром|Хром
choice.haember|Glut|Ember|Жар|Жар
choice.haprism|Prisma|Prism|Призма|Призма
choice.hasigil|Siegel|Sigil|Печатка|Печать
choice.hawisp|Irrlichter|Wisps|Вогники|Огоньки
choice.haribbon|Bänder|Ribbons|Стрічки|Ленты
choice.hapetals|Blüten|Petals|Пелюстки|Лепестки
choice.haarc|Lichtbögen|Arcs|Дуги|Дуги
choice.hashards|Splitter|Shards|Уламки|Осколки
choice.hamist|Nebel|Mist|Туман|Туман
choice.cryorbit|Umlaufbahn|Orbit|Орбіта|Орбита
choice.crysigil|Siegel|Sigil|Печатка|Печать
choice.cryaurora|Polarlicht|Aurora|Полярне сяйво|Северное сияние
choice.crybloom|Blüte|Bloom|Цвіт|Цветение
choice.cryhelix|Helix|Helix|Спіраль|Спираль
choice.crystar|Stern|Star|Зоря|Звезда
choice.wppin|Nadel|Pin|Шпилька|Булавка
choice.wpcrystal|Kristall|Crystal|Кристал|Кристалл
choice.wpring|Ring|Ring|Кільце|Кольцо
choice.tpmatch|Passend zum Totem|Matches the totem|Під тотем|Под тотем
choice.tpnova|Nova|Nova|Нова|Нова
choice.tpphoenix|Phönix|Phoenix|Фенікс|Феникс
choice.tpgalaxy|Galaxie|Galaxy|Галактика|Галактика
choice.tpsakura|Sakura|Sakura|Сакура|Сакура
choice.tpsigil|Siegel|Sigil|Печатка|Печать
choice.tpfrost|Frost|Frost|Мороз|Мороз
choice.tpglitch|Glitch|Glitch|Глітч|Глитч
choice.tpsoul|Seelen|Souls|Душі|Души
choice.phoenix|Phönix|Phoenix|Фенікс|Феникс
choice.angel|Engel|Angel|Ангел|Ангел
choice.copper|Kupfer|Copper|Мідь|Медь
choice.knight|Ritter|Knight|Лицар|Рыцарь
choice.hat_aetheris|Aetheris-Krone|Aetheris crown|Корона Aetheris|Корона Aetheris
choice.hat_aurorahalo|Polarlicht-Ring|Aurora halo|Сяйний німб|Нимб сияния
choice.hat_beanie|Bommelmütze|Beanie|Шапка з помпоном|Шапка с помпоном
choice.hat_visor|Datenbrille|Visor|Візор|Визор
choice.hat_frostcrown|Frostkrone|Frost crown|Крижана корона|Ледяная корона
choice.hat_horns|Hörner|Horns|Роги|Рога
choice.hat_antlers|Geweih|Antlers|Оленячі роги|Оленьи рога
choice.hat_samurai|Samurai-Helm|Samurai helmet|Шолом самурая|Шлем самурая
choice.hat_tophat|Zylinder|Top hat|Циліндр|Цилиндр
choice.hat_flowers|Blumenkranz|Flower crown|Вінок|Венок
choice.hat_wolf|Wolf|Wolf|Вовк|Волк
choice.hat_planet|Monde|Moons|Місяці|Луны
choice.wing_aetheris|Aetheris-Flügel|Aetheris wings|Крила Aetheris|Крылья Aetheris
choice.wing_noir|Noir-Flügel|Noir wings|Крила нуар|Крылья нуар
choice.wing_glass|Glasflügel|Glass wings|Скляні крила|Стеклянные крылья
choice.item_aetherblade|Ätherklinge|Aether blade|Клинок ефіру|Клинок эфира
choice.item_auroratwin|Doppelklinge|Twin blade|Подвійний клинок|Двойной клинок
choice.item_iceaxe|Eisaxt|Ice axe|Крижана сокира|Ледяной топор
choice.item_moonstaff|Mondstab|Moon staff|Місячний посох|Лунный посох
choice.item_book|Zauberbuch|Spell book|Книга чар|Книга чар
choice.item_fan|Fächer|Fan|Віяло|Веер
choice.item_umbrella|Schirm|Umbrella|Парасоля|Зонт
choice.item_feather|Feder|Quill|Перо|Перо
choice.item_hammer|Runenhammer|Rune hammer|Рунічний молот|Рунный молот
choice.item_dagger|Dolch|Dagger|Кинджал|Кинжал
choice.item_crossbolt|Blitz|Lightning bolt|Блискавка|Молния
choice.item_snowglobe|Schneekugel|Snow globe|Снігова куля|Снежный шар
color.hexhint|Hex-Code, dann Enter|Hex code, then Enter|Hex-код, потім Enter|Hex-код, затем Enter
desc.headwear|Kopfschmuck als 3D-Modell: Kronen, Helme, Hörner, Mützen und Kopfhörer.|3D headwear: crowns, helmets, horns, hats and headphones.|3D-прикраси на голову: корони, шоломи, роги, шапки й навушники.|3D-украшения на голову: короны, шлемы, рога, шапки и наушники.
option.accent|Akzentfarbe|Accent colour|Акцентний колір|Акцентный цвет
section.look|Aussehen|Look|Вигляд|Вид
section.color|Farbe|Colour|Колір|Цвет
section.values|Werte|Values|Значення|Значения
section.toggles|Schalter|Switches|Перемикачі|Переключатели
section.keys|Tasten|Keys|Клавіші|Клавиши
section.mainhand|Haupthand|Main hand|Основна рука|Основная рука
section.offhand|Nebenhand|Off hand|Друга рука|Вторая рука
section.pose|Haltung|Hold|Хват|Хват
section.reload|Nachladen|Cooldown|Перезаряджання|Перезарядка
section.whirl|Wirbel|Whirl|Вихор|Вихрь
section.heat|Hitze|Heat|Спека|Жар
section.crystals|Kristalle|Crystals|Кристали|Кристаллы
section.lens|Linse|Lens|Лінза|Линза
section.slash|Schnitt|Slash|Розріз|Разрез
section.timing|Ablauf|Timing|Час|Тайминг
section.audio|Klang|Sound|Звук|Звук
section.clouds|Wolken|Clouds|Хмари|Облака
section.storm|Gewitter|Storm|Гроза|Гроза
section.ground|Boden|Ground|Земля|Земля
section.health|Leben|Health|Здоров’я|Здоровье
section.food|Hunger|Hunger|Голод|Голод
section.armor|Rüstung|Armour|Броня|Броня
section.xp|Erfahrung|Experience|Досвід|Опыт
section.projectiles|Geschosse|Projectiles|Снаряди|Снаряды
section.trigger|Auslöser|Triggers|Коли|Когда
section.motion|Bewegung|Motion|Рух|Движение
section.glow|Leuchten|Glow|Світіння|Свечение
section.break|Abbauen|Breaking|Ламання|Ломание
section.place|Setzen|Placing|Встановлення|Установка
section.animation|Animation|Animation|Анімація|Анимация
section.flash|Blitz|Flash|Спалах|Вспышка
section.stars|Sterne|Stars|Зорі|Звёзды
section.grading|Tönung|Tint|Відтінок|Оттенок
section.light|Licht|Light|Світло|Свет
section.season|Jahreszeit|Season|Пора року|Время года
section.clock|Uhrzeit|Time|Час|Время
section.mention|Erwähnung|Mentions|Згадки|Упоминания
section.handling|Gegenstände|Items|Предмети|Предметы
section.mood|Stimmung|Mood|Настрій|Настроение
"""

TEXTS = {}
for line in LINES.strip().splitlines():
    key, *words = line.split("|")
    assert len(words) == 4 and all(words) and f"whitevisuals.{key}" not in TEXTS, line
    TEXTS[f"whitevisuals.{key}"] = words

# Module, die es nicht mehr gibt, und der frühere Server-Schutz
GONE = "arraylist autogg commandsafe coords emotes fps handskin handtrail killcards killedit killspray kithelper lootbox nbttooltips realhands seasons serverguard".split()


def apply(texts):
    texts.update(TEXTS)
    for key in list(texts):
        part = key.split(".")
        if part[1] in ("module", "desc") and part[2] in GONE or key.startswith(("whitevisuals.guard.reason", "key.whitevisuals.inspect", "key.whitevisuals.zoom")) \
                or key in {f"whitevisuals.guard.{k}" for k in ("title", "locked", "check", "here", "realhmi")}:
            del texts[key]
