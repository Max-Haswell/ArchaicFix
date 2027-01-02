# Аудит кода ArchaicFix

Проверены исходники в `src/main/java` (175 файлов), кроме vendored-кода (`zone/rong/loliasm`, `ca/fxco/memoryleakfix`), который по требованию не меняется. Поиск по шаблонам (пустые и широкие `catch`, `printStackTrace`, статические коллекции, потоки и executor'ы) и чтение найденных мест. Полный построчный разбор всех файлов не выполнялся.

## Найденные проблемы и исправления

| # | Файл | Проблема | Предложенное исправление | Статус |
|---|---|---|---|---|
| 1 | `helpers/SoundDeviceThread.java` | `previousDefault.equals(...)` даёт NPE, если устройство по умолчанию `null`. Внешний `catch` завершает поток, и слежение за звуком останавливается до конца сессии. | Использовать `Objects.equals`, а каждую итерацию оборачивать отдельно: ошибка одной проверки не останавливает поток. | Исправлено в v5 |
| 2 | `helpers/SoundDeviceThread.java` | Ветка `previousDefault == null` делает `continue` раньше `Thread.sleep(1000)`. Если устройство постоянно `null`, цикл крутится без паузы. | Пауза выполняется в каждой итерации, проверка вынесена в `checkSoundDevice`. | Исправлено в v5 |
| 3 | `helpers/SoundDeviceThread.java` | `isDisconnected(device)` вызывается с `device == null`. | Проверка `device != null` перед `isDisconnected`. | Исправлено в v5 |
| 4 | `mixins/common/dragonapi/MixinReikaWorldHelper.java` | Статический `WeakHashMap` используется без синхронизации из `isFakeWorld`, который может вызываться из нескольких потоков. Возможна порча структуры. | `Collections.synchronizedMap`, инициализация при загрузке класса (ленивое создание убрано). | Исправлено в v5 |
| 5 | `helpers/CascadeDetectionHelper.java` | `getCallingStack` молча проглатывает `Throwable`, и причина сбоя не видна. | Записывать ошибку в лог на уровне debug. Широкий `catch` оставлен, так как `invokeExact` объявляет `Throwable`. | Исправлено в v5 |
| 6 | `mixins/common/mo/MixinMatterRegistrationHandler.java` | Поле `theMatterThread` записывается и читается из разных потоков без `volatile`. | `volatile`. | Исправлено в v5 |
| 7 | `asm/Mixin.java`, `asm/TargetedMod.java`, `ArchaicFix.java` | Phosphor отключался для CubicChunks в `preinit`, уже после выбора миксинов, поэтому отключения не происходило. | Добавлен `TargetedMod.CUBIC_CHUNKS`, группы Phosphor исключают его через `addExcludedMod`. | Исправлено в v4 |
| 8 | `thaumcraft/MappingsHandler.java` | Ошибки генерации хешей предметов проглатываются молча. | Запись в лог на уровне debug. | Исправлено в v4 |
| 9 | `mcmod.info`, `ArchaicFix.java` | Требование UniMixins в `mcmod.info`/`@Mod` было `>= 0.1.16`. | Повышено до `>= 0.3.2`. | Исправлено в v4 |

## Проверено и не признано ошибкой

- `MixinGuiContainerCreative.takePendingResult` вызывает `Future.get()` только после `isDone()`, поэтому не блокирует главный поток.
- `OreDictIterator` и `MixinBlock.arch$getThreadedData` в коде отсутствуют: удалены коммитом 290881a.
- `recipesHoldingPotentialItems` (ArrayList): конкурентного доступа с изменением нет, `ConcurrentModificationException` по коду не возникает.
- `EarlyStringPool` синхронизирован через `synchronized (POOL)`.
- `LightingEngine.WRONG_THREAD_WARNED` использует `ConcurrentHashMap.newKeySet()`.
- `MixinThreadDownloadImageData`: пул создан один раз и готов к работе из нескольких потоков.

## Не проверено

- Modid Matter Overdrive: в `TargetedMod` указан `mo`, но проверить его по исходникам мода в песочнице не удалось. Если modid другой, миксины `mo` не применяются, и это не даёт ошибки.
- `recipe/RecipeCacheLoader.java`: не разбирался построчно.
- `ConfigurationManager` (`configs`, `configToClassMap` — обычные `HashMap`): используется при старте, ожидается однопоточный доступ. Нужна проверка, что конфигурация не читается из других потоков.
- Исправления из пунктов 1–6 проверены только сборкой в CI, в игре не запускались.

## Второй проход аудита (v10)

| # | Файл | Проблема | Исправление | Статус |
|---|---|---|---|---|
| 10 | `thaumcraft/MappingsHandler.java` | Хеши предметов писались в общий кэш Thaumcraft из параллельного потока. Если кэш не потокобезопасен, данные портятся. | Хеши считаются параллельно, запись идёт последовательно из одного потока. | Исправлено в v10 |
| 11 | `mixins/common/tc4tweaks/MixinGenerateItemHash.java` | После построения хешей `MappingsHandler.fastMap` обнуляется, а redirect продолжает его читать. Любой вызов `generateItemHash` позже даёт NPE. | Если `fastMap == null`, используется исходный итератор `view.iterator()`. | Исправлено в v10 |
| 12 | `recipe/RecipeCacheLoader.java` | Пустой ключ проверяется после сбора всех рецептов, работа впустую. | Проверка переносится в начало метода. | Исправлено в v10 |
| 13 | `mixins/client/core/MixinGuiContainerCreative.java` | Ошибка одного зачарования роняет заполнение всего креативного списка. | `try` на каждое зачарование с записью в лог. | Исправлено в v10 |

Проверено и не признано ошибкой (второй проход): пустые `catch` в `ArchaicFix` (проверка наличия классов) и `MixinGuiContainerCreative` (отмена задачи) намеренные. Логика `RecipeCacheLoader` верна: рецепт подходит, только если все предметы ключа входят в его `potentialItems`.

Не проверено: исходники Thaumcraft и tc4tweak в песочнице доступны только частично. Потокобезопасность `GuiResearchRecipe.cache` не подтверждена, поэтому фикс сделан по худшему случаю.

## Третий проход аудита (v11)

| # | Файл | Проблема | Исправление | Статус |
|---|---|---|---|---|
| 14 | `lighting/world/lighting/LightingEngine.java` | Цикл затемнения не проверял `curChunk == null`. Если чанк выгрузился после постановки позиции в очередь, `posToState(pos, null)` даёт NPE. Первый цикл и яркостной цикл эту проверку имеют. | Пропуск элемента при `curChunk == null`, как в первом цикле. | Исправлено в v11 |
| 15 | `helpers/LetsEncryptHelper.java` | Поток `cacerts` через `Files.newInputStream` не закрывался. Утечка дескриптора при каждом запуске. | Закрытие через try-with-resources. | Исправлено в v11 |
| 16 | `helpers/LetsEncryptHelper.java` | Если PEM-ресурс отсутствует в jar, `generateCertificate(null)` даёт NPE. Она не входит в перехватываемые `IOException` и `GeneralSecurityException`, и может сорвать запуск. | Проверка `null` с записью ошибки в лог и выходом без изменения trust store. | Исправлено в v11 |
| 17 | `helpers/BuiltInResourcePack.java` | `File.listFiles` может вернуть `null` (ошибка ввода-вывода или каталог удалён после `isDirectory()`). Цикл упадёт с NPE. | Проверка `null`, возврат пустого набора доменов. | Исправлено в v11 |

Проверено и не признано ошибкой (третий проход):
- `PooledLongQueue`: структура корректна. `Pool` создаётся на каждый `LightingEngine`, а движок защищён проверкой потока, поэтому `ArrayDeque` в пуле не разделяется между потоками.
- `LoadControllerHelper`: порядок инициализации статиков корректен, `get(0)` защищён `containsKey`.
- `DragonAPIHelper`: отсутствие `version_dragonapi.properties` обработано через `is != null`. Файл не входит в мод, его предоставляет DragonAPI.
- `MixinWorld`: серверные вызовы защищены `isRemote`.

Остаётся на следующий проход (не разобрано построчно): `ConfigurationManager`, `IConfigElementProxy`, `MixinChunk` (395 строк), `LightingHooks`, `asm/Mixin.java`. Также кэш `entityOptimizationIgnoreSet` в `MixinWorld` читается из конфига один раз: изменение списка без перезапуска не применится (поведение, не ошибка).

## Четвёртый проход аудита (v12)

| # | Файл | Проблема | Исправление | Статус |
|---|---|---|---|---|
| 18 | `lighting/world/lighting/LightingHooks.java`, `getFlagIndex` | Кодирование флагов соседних границ чанков не было взаимно однозначным: 8 комбинаций (4 стороны × 2 направления оси) давали только 4 индекса (проверено перебором). `scheduleRelightChecksForBoundary` читает флаги одной границы и обнуляет слот. Если слот общий, обработка одной границы стирала ожидающие проверки другой. Результат: пропущенные обновления освещения на стыках чанков. | Пять непересекающихся полей: тип света (1 бит), сторона (2 бита), направление оси (1 бит), IN/OUT (1 бит). Все 32 комбинации дают разные индексы в диапазоне 0..31 (проверено перебором). | Исправлено в v12 |

Совместимость сохранённых данных: флаги `NeighborLightChecks` в NBT сохраняются массивом по индексам. Флаги, записанные старой схемой, после обновления будут прочитаны с новым смыслом. Это касается только незавершённых проверок границ на момент обновления. Для них возможна одноразовая пропущенная проверка освещения на стыке, пока чанк не будет перепроверен. Если это важно, решается отдельным миграционным шагом.

Проверено и не признано ошибкой (четвёртый проход):
- `ConfigurationManager`: `configs` и `configToClassMap` заполняются вместе в `registerConfig`, поэтому `configClasses == null` в `onConfigChanged` недостижим.
- `IConfigElementProxy`: простой делегатор, приведений типов нет.
- `MixinChunk`: `storageArrays[...]` защищён `null`-проверками, индекс секции ограничен вызывающим кодом.
- `asm/Mixin.java`: `split`, `get(0)` и обращения к массивам не используются без проверки.

Пройдены все основные файлы `src/main/java`. Vendored-код (`zone/rong/loliasm`, `ca/fxco/memoryleakfix`) по-прежнему вне аудита.

## Пятый проход аудита (v13)

| # | Файл | Проблема | Исправление | Статус |
|---|---|---|---|---|
| 19 | `helpers/CascadeDetectionHelper.java`, `findModContainer` | `ListMultimap.get` никогда не возвращает `null`: для пакета без владельца приходит пустой список. Проверка `containers != null` не срабатывала, и `containers.get(0)` бросал `IndexOutOfBoundsException`. Стек вызовов содержит классы из `java.*` и других пакетов без мода, поэтому путь частый. | Проверка `!containers.isEmpty()`. | Исправлено в v13 |
| 20 | `mixins/common/mo/MixinMatterRegistrationHandler.java`, `runCalculationThread` | Поток расчёта рецептов Matter не был daemon: долгий расчёт мог не дать JVM завершиться при выходе из игры. | `setDaemon(true)`. | Исправлено в v13 |
| 21 | `mixins/client/core/MixinMinecraft.java`, `checkServerStopped` | Пустой `catch (InterruptedException)` терял флаг прерывания. | `Thread.currentThread().interrupt()`. | Исправлено в v13 |

Проверено и не признано ошибкой (пятый проход): поиск по `Multimap.get(...) == null` по всему коду дал одно совпадение, и это фильтр `removeIf`, а не проверка результата `get`. `FastObjectTag` в `MappingsHandler` берёт `list.get(0)` из списка, который формируется только непустым. Потоки `SoundDeviceThread` и `MixinGuiContainerCreative` корректно восстанавливают флаг прерывания.

## Шестой проход аудита (v14)

Проверены все 16 `@Overwrite` в 7 файлах (`MixinLongHashMap`, `MixinModCandidate`, `MixinChunk`, `MixinExtendedBlockStorage`, `MixinWorld_Lighting`, `MixinMatterRegistrationHandler`, `MixinBlockOre`).

| # | Файл | Проблема | Исправление | Статус |
|---|---|---|---|---|
| 22 | `mixins/common/core/MixinModCandidate.java` | `packageSet` создаётся только в редиректе конструктора. Если путь создания его обойдёт, `addClassEntry` и `getContainedPackages` упадут с NPE. Кроме того, `name.substring(0, lastIndexOf('.'))` падает на имени без точки. | Ленивая инициализация `packageSet`, проверка `dot < 0` с возвратом, `getContainedPackages` возвращает пустой список при `null`. | Исправлено в v14 |

Проверено и не признано ошибкой:
- `MixinLongHashMap.getHashedKey`: хеш корректен, равенство ключей проверяется отдельно.
- `MixinBlockOre.getLightValue`: метаданные блока всегда неотрицательны.
- `MixinWorld_Lighting`: движок создаётся в конструкторе мира до первого обращения.

Непроверено (нужны исходники Minecraft, которых нет в песочнице):
- `MixinExtendedBlockStorage`: кэш `lightRefCount` сбрасывается во всех четырёх переопределённых сеттерах. Если какой-то код пишет в `NibbleArray.data` или в поле `blocklightArray`/`skylightArray` напрямую, минуя сеттеры, кэш `isEmpty()` может устареть. Это предположение, не подтверждённая ошибка.

## Седьмой проход аудита (без изменений кода)

Новых ошибок не найдено. Проверено:
- `LightingEngine`: очередь затемнения/осветления (индексы очередей 0..15, логика `max(nLight - opacity)` совпадает с исходным алгоритмом), раскладка битов координат (X и Z смещены на 2^25, Y проверяется битом переполнения `yCheck`, заём не портит соседние поля).
- JSON-конфиги миксинов (`mixins.archaicfix*.json`) валидны; список миксинов формируется в `asm/Mixin.java`. Все 113 имён из `addCommonMixins`/`addClientMixins`/`addSidedMixins` указывают на существующие классы. Строки `archaicFix.disableMC129` и `archaicFix.disableFastReikaWorldHelper` — это имена системных свойств, а не классы.

Код мода в этом проходе не менялся, поэтому новый релиз не выпускался. Последний релиз — v14.

## Исправления по логу запуска (v19)

Лог на старте показал два конфликта миксинов с Angelica. Оба — одинаковые функции в двух модах: Angelica применяла свою копию, а наша пропускалась (или наоборот, наша перехватывала редирект, и Angelica пропускалась). Исключаем нашу копию только при наличии Angelica.

| # | Конфликт в логе | Решение | Статус |
|---|---|---|---|
| 23 | `MixinLongHashMap`: `func_76155_g` перезаписан Angelica, наш метод пропущен | Миксин вынесен в группу `LONG_HASH_MAP` с `addExcludedMod(ANGELICA)` | Исправлено в v19 |
| 24 | `@Redirect` на `provideChunk` в `originalLoadChunk`: наш редирект (приоритет 1000) занял место Angelica (999), её `sodium$populateChunkWithBiomes` пропущен | Редирект биомов вынесен в `MixinChunkProviderServerBiomes`, группа `CHUNK_BIOME_POPULATION` с `addExcludedMod(ANGELICA)`. Спавн-чанки и каскад остаются в `MixinChunkProviderServer` | Исправлено в v19 |

Без Angelica поведение не меняется: наши миксины применяются как раньше.

## Пересечения с Angelica по таргетам (v20)

Сравнены таргеты миксинов ArchaicFix и Angelica (исходники Angelica из репозитория GTNewHorizons/Angelica).

| # | Пересечение | Решение | Статус |
|---|---|---|---|
| 25 | Дальность прорисовки: Angelica ограничивает view distance значением 32 (`ModifyArgs` в `PlayerManager.func_152622_a`), наш `MAX_RENDER_DISTANCE` меняет константу 20 на `newMaxRenderDistance`. Итог зависел от порядка применения. | При наличии Angelica группа `MAX_RENDER_DISTANCE` отключается целиком (`MixinPlayerManager`, `MixinGameSettings`, `MixinRenderGlobal`). Дальность задаёт только Angelica. Без Angelica поведение не меняется. | Исправлено в v20 |

Проверено и не признано дублем: `ChunkProviderClient.loadChunk` (наш миксин проверяет поток загрузки, Angelica отслеживает статусы чанков), `RenderItem.renderDroppedItem` и `Minecraft.runTick` (разные функции). Группы `ARCHAIC_CORE` и `OPTIMIZE_WORLD_UPDATE_LIGHT` в Angelica отключаются сами при ArchaicFix.

## Пересечения по таргетам, второй проход (v21)

| # | Пересечение | Решение | Статус |
|---|---|---|---|
| 26 | `MixinMinecraft.getFancyGrass`: наш `@Redirect` на поле `GameSettings.fancyGraphics` в `runGameLoop` всегда возвращает `true`. Angelica (`angelica$applyGrassQuality`, `@ModifyExpressionValue`) читает то же поле и подставляет значение из своего конфига. Конфликт в логе не появляется, но наш редирект дублирует её функцию. | Редирект вынесен в `MixinMinecraftFancyGrass`, группа `FANCY_GRASS` с `addExcludedMod(ANGELICA)`. Без Angelica поведение не меняется. | Исправлено в v21 |

Проверено и не дубль: `runGameLoop` в `MixinMinecraft` (наши редиректы на `Display.isActive` и вызов GC) и остальные редиректы `runGameLoop` у Angelica бьют в другие инструкции (`glFlush`, `chunksUpdated`, `Thread.yield`, `Display.sync`).

## Третий проход, записан в v22 (исправления уже в ветке)

Эти пункты найдены в третьем проходе и исправлены в коде ветки до этой записи. Здесь они зафиксированы в журнале.

| # | Место | Проблема | Решение | Статус |
|---|---|---|---|---|
| 27 | `lighting/world/lighting/LightingHooks.getFlagIndex` | Формула `(xOffset+1)<<2 \| (zOffset+1)<<1 \| ...` давала коллизии: биты соседних полей перекрывались, и разные границы могли делить один флаг. Сброс флага одной границы терял проверки другой. | Индекс собирается из непересекающихся битов: тип света (1 бит), направление (2 бита), направление оси (1 бит), сторона границы (1 бит). Все значения лежат в `FLAG_COUNT = 32`. | Исправлено |
| 28 | `lighting/world/lighting/LightingEngine`, цикл затемнения | `curChunk` может быть `null`, если чанк выгружен после постановки позиции в очередь. | Такие позиции пропускаются. | Исправлено |
| 29 | `lighting/world/lighting/LightingEngine.getCursorCachedLight` | Чтение света при `curChunk == null` давало NPE. | При `null` возвращается 0. | Исправлено |
| 30 | `lighting/world/lighting/LightingEngine`, предупреждение о потоке | Предупреждение о доступе из чужого потока печаталось на каждом обращении (спам в логе). | Каждый поток предупреждается один раз (`WRONG_THREAD_WARNED`). | Исправлено |
| 31 | `helpers/LetsEncryptHelper` | Поток `cacerts` не закрывался; при отсутствии PEM в jar `getResourceAsStream` возвращал `null`, и это приводило к ошибке. | Потоки в `try-with-resources`, при `null` в логе ошибка и trust store не меняется. | Исправлено |
| 32 | `helpers/BuiltInResourcePack.getDomains` | `assetsDir.listFiles(...)` может вернуть `null` (ошибка ввода-вывода или каталог исчез), затем цикл падал с NPE. | При `null` возвращается уже собранный список. | Исправлено |
| 33 | `mixins/common/core/MixinModCandidate` | `packageSet` мог остаться `null`, если путь не прошёл через конструктор-редирект; имя без точки давало исключение в `substring`. | Ленивая инициализация `packageSet`, пропуск имени без точки, `getContainedPackages` безопасен при `null`. | Исправлено |

Примечание: в журнале пункты 27–33. Пункт 33 относится к пункту 22 (v14) как повторная проверка того же класса.

## Восьмой проход (v23), без изменений кода

| # | Место | Результат |
|---|---|---|
| 34 | `MixinSplashProgress`, подпись версии | Подпись берёт `Tags.DISPLAY_VERSION`, которое в `build.gradle` задаётся из `project.version` (`v23`). `Tags.VERSION` (числовой) на экране не используется. Сборка компилируется, значит поле существует. Содержимое jar через релиз в песочнице не скачивается, поэтому значение подтверждено конфигурацией, а не чтением jar. |
| 35 | `recipe/RecipeCacheLoader` | Фильтр корректен: ключ собран из всех предметов сетки, рецепт может совпасть только если использует все эти предметы. Исправление не нужно. |
| 36 | `config/ConfigurationManager`, `configs`/`configToClassMap` | Запись только в `registerConfig` на старте. Чтение при изменении конфигов в главном потоке. Гонки нет. |
| 37 | `ArchaicFix.removeThaumcraftLeak`, пустой `catch (Exception ignored)` | Намеренно: проверка наличия класса Thaumcraft API. Исключение ожидаемо. |
| 38 | `ca/fxco/memoryleakfix/MemoryLeakFix`, `printStackTrace` | Ошибки при очистке кеша миксинов выводятся в лог, дальше работа продолжается. Исправление не нужно. |

## Девятый проход (v24)

| # | Место | Проблема | Решение | Статус |
|---|---|---|---|---|
| 39 | `zone/rong/loliasm/api/LoliReflector.defineClass(loader, Class)` | `available()` не гарантирует полный размер класса, поток не закрывался, `null` из `getResourceAsStream` давал NPE. Метод сейчас не вызывается (вызов закомментирован), поэтому в игре не проявляется. | Полное чтение через `ByteStreams.toByteArray`, поток в `try-with-resources`, `null` отлавливается понятным сообщением. | Исправлено в v24 |
| 40 | `helpers/DragonAPIHelper.isVersionInInclusiveRange` | Проверка `null` для ресурса и обработка ошибок разбора есть. | Исправление не нужно. | Проверено |

## Десятый проход (v25): группа Matter Overdrive

| # | Место | Проблема | Решение | Статус |
|---|---|---|---|---|
| 41 | `asm/TargetedMod.MATTER_OVERDRIVE("mo")` | Modid Matter Overdrive (1.7.10, Legacy Edition, исходники на GitHub) — `matteroverdrive`. Из-за неверного modid группа `MATTER_OVERDRIVE` (`addRequiredMod`) никогда не применяется. Поэтому исправления `mo` из пунктов 6 и 20 в игре не действовали. | Не исправлено: modid `matteroverdrive` включит группу, а её миксины написаны под другую версию мода (см. 42–43). Решение нужно принять вместе с версией Matter Overdrive, которую использует пользователь. | Открыто |
| 42 | `mixins/common/mo/MixinMatterRegistrationHandler` | `@Shadow registryPath` и `@Overwrite runCalculationThread()` (без аргументов). В исходнике Legacy Edition такого поля и метода нет (есть `runCalculationThread(World)`). Включение группы с правильным modid приведёт к ошибке загрузки миксинов. | Нужна версия Matter Overdrive, под которую писались миксины, либо переписать под текущий API. | Открыто |
| 43 | `mixins/common/mo/MixinMatterRegistry.skipCalcIfExists` | Сигнатура обработчика `(String path, ...)`, а целевой метод `needsCalculation(File file)`. Несовпадение типов даёт ошибку инъекции. | Привести тип параметра к `File` (`file.exists()`). Исправление имеет смысл вместе с 42. | Открыто |

Поправка к пунктам 6 и 20: их исправления были написаны, но в игре с текущим modid не применялись.
