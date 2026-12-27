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
