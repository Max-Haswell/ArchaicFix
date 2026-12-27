# Анализ репозитория ArchaicFix (ветка `arena/84512e4b-archaicfix`)

> Контекст: ветка ответвлена от коммита `0f444d1` (`v0.8.2`), рабочая копия чистая.
> Удалённый репозиторий — `Max-Haswell/ArchaicFix` (форк от `embeddedt/ArchaicFix`).
> Объём: **177 Java-файлов, ~9 169 строк кода** + 12 ресурсов (~1 МБ исходников).

---

## 1. Что это за проект

**ArchaicFix** — мод для Minecraft 1.7.10, собранный на Gradle (RetroFuturaGradle / GTNH-конвенции) поверх фреймворка **Mixin** (GTNHMixins + UniMixins). Он не добавляет игровой механики, а представляет собой набор **исправлений багов, твиков и оптимизаций** ядра игры и совместимости с другими модами.

Ключевые классы функциональности (по README и коду):
- Бэкпорт движка освещения **Phosphor** (исправляет «знаменитые фризы 1.7»).
- Улучшенная реализация `LongHashMap` (вместе с Phosphor убирает стuttering).
- Опциональное **окклюзионное отсечение** в стиле 1.8 (скрыто по умолчанию).
- Потоковое/асинхронное освещение (`ThreadedBlockData`).
- Множество фиксов памяти, гонок, CME-крэшей при генерации мира.
- Совместимость с ~25 другими модами (GT6, AE2, Botania, Mekanism, Thaumcraft, OptiFine, FastCraft и т.д.).

---

## 2. Архитектура

### 2.1 Два точки входа (разделение early/late)
- `ArchaicCore` (`IFMLLoadingPlugin` + `IEarlyMixinLoader`) — грузится на самом раннем этапе. В static-блоке: инициализация `VampirismTransformer`, регистрация конфига, замена SSL-контекста (Let's Encrypt). Возвращает early-миксины и ASM-трансформер `ArchaicTransformer`.
- `ArchaicFix` (`@Mod`) — обычный мод с жизненным циклом FML (`preinit`/`init`/`serverStart`/...). Содержит бизнес-логику фиксов.

Это **правильный паттерн** для тяжёлых модов: ранняя загрузка нужна для патчинга классов ядра до их первой загрузки.

### 2.2 Центральный реестр миксинов — `asm/Mixin.java`
Это «сердце» мода (~303 строки). Вместо статичных JSON-списков используется **enum `Mixin`, реализующий `IMixins`**, с декларативным `ArchaicBuilder` (`setApplyIf`, `addRequiredMod`, `addExcludedMod`, `setPhase(Phase.EARLY|LATE)`).

Преимущества подхода:
- Условная активация на основе **флагов конфига**, **наличия/отсутствия модов** и **фазы загрузки** — в одном месте.
- Мод-специфичные фиксы (GT6, AE2, Botania, ...) применяются **только при наличии целевого мода** (`addRequiredMod(TargetedMod.X)`).
- Конфликты предотвращаются через `addExcludedMod` (Hodgepodge, OptiFine, FastCraft, CoFHCore, ShipsMod, Supernova, CubicChunks).

Недостаток: enum получается **монолитным** и растёт вместе с количеством модов (сейчас ~30 групп миксинов).

### 2.3 Конфигурация
- Аннотационный подход (`@Config`, `@Config.Comment`, `@Config.DefaultBoolean`, `@Config.RangeInt`, `@Config.RequiresMcRestart`) — это **бэкпорт аннотаций Forge 1.12+** (кредит FalsePattern).
- `ConfigurationManager` (268 строк) отвечает за регистрацию/загрузку; есть GUI-фабрика конфига.
- В `ArchaicConfig` **~55 булевых/интовых опций**, большинство с человекочитаемыми комментариями. Хорошая документация inline.

### 2.4 Движок освещения (Phosphor backport)
Самая сложная подсистема:
- `lighting/world/lighting/LightingEngine.java` — **608 строк**, реализует `ILightingEngine`.
- Использует `PooledLongQueue` — координаты блоков **упаковываются в `long`** (x/y/z + чанк) для экономии памяти и скорости.
- Потоковая безопасность: проверка владельца потока (`ownedThread`), `ReentrantLock`, флаг `ENABLE_ILLEGAL_THREAD_ACCESS_WARNINGS`.
- `lighting/LightingHooks.java` (438 строк) — точки интеграции с ванильными классами.
- Модульный API (`lighting/api/*`): `ILightingEngine`, `IChunkLighting` и т.д., что позволяет ChunkAPI подключаться к движку.

### 2.5 Другие заметные модули
- `helpers/` (11 файлов): утилиты совместимости (DragonAPI, ChickenChunks, OreDict, Let's Encrypt, звук).
- `recipe/`: кэширование совпадений рецептов (экспериментально, `cacheRecipes`).
- `ducks/`: интерфейсы-«утки» (duck typing) для расширения чужих классов через миксины.
- Вендоренный код: `ca.fxco.memoryleakfix.MemoryLeakFix` (бэкпорт MemoryLeakFix) и `zone.rong.loliasm.api.*` (помощники от LoliASM).

---

## 3. Метрики и распределение

| Пакет | Файлов | Роль |
|---|---|---|
| `mixins/common/core` | 42 | Базовые фиксы ядра (чанки, сущности, мир) |
| `mixins/client/core` | 20 | Клиентские фиксы (рендер, GUI, сплэш) |
| `helpers` | 11 | Совместимость с модами/утилиты |
| `config` | 9 | Конфигурация |
| `mixins/common/lighting` | 7 | Phosphor |
| `lighting/*` | ~14 | Движок освещения |

Охвачено целевых модов (через `TargetedMod`): **~27** (GT6, AE2, Botania, Mekanism, Thaumcraft, OptiFine, FastCraft, ChickenChunks, JourneyMap, ProjectE, Waystones, DIVINERPG, ARS_MAGICA_2, FOODPLUS, MATTER_OVERDRIVE, CHUNK_PREGENERATOR, MRTJP, DIVERSITY, THERMAL*, ADVENT_OF_ASCENSION, CHUNKAPI, COFHCORE, HODGEPODGE, SHIPSMOD, SUPERNOVA, EXTRAUTILS, CHICKENCHUNKS).

---

## 4. Качество кода и технический долг

### 4.1 🔴 Мёртвый/отключённый код — `ThreadedBlockTransformer`
```java
public byte[] transform(...) {
    /* FIXME this doesn't work outside dev at the moment */
    if(true)
        return basicClass;   // <- весь трансформер ПОЛНОСТЬЮ ВЫКЛЮЧЕН
    ...
}
```
- Весь класс-трансформер сейчас **no-op** (ранний возврат). Две пометки `FIXME` (в т.ч. «assumes a double is at the top of the stack») указывают, что это недоделанная попытка потокового доступа к границам блоков.
- Связанный `ThreadedBlockData` и `IWorldRenderer`/`WorldRendererDistanceHelper` реально используются для окклюзионного отсечения, но сама «потоковая» часть неактивна.
- **Рекомендация:** либо завершить/включить, либо удалить `if(true)`-заглушку и пометить как WIP, чтобы не вводить в заблуждение.

### 4.2 🟡 `printStackTrace()` вместо логирования
18 мест используют `printStackTrace()`. Особенно много в `zone/rong/loliasm/api/LoliReflector.java` (~12 вызовов). Для мода это плохая практика:
- вывод не попадает в лог-файл Forge структурированно;
- нет уровней (ERROR/WARN), нельзя отключить;
- в vendored-коде это допустимо, но в собственном (`ConfigurationManager`, `DragonAPIHelper`, `MixinGuiContainerCreative`, `MappingsHandler`, `VampirismTransformer`) стоит заменить на `ArchaicLogger`/`LOGGER.error(..., e)`.

### 4.3 🟡 Закомментированная логика
- `ArchaicFix.doVersionCheck()` (`@NetworkCheckHandler`) — **всё тело закомментировано**, метод просто `return true`. То есть проверка версии мода на мультиплеере отключена (намеренно, чтобы не ловить ложные негативы, но это стоит задокументировать).
- В `preinit` закомментированы `SoundSystemConfig.setNumber*Channels(...)`.
- `settings.gradle` содержит закомментированный блок MappingGenerator и FIXME «seems to be broken with newer script».

### 4.4 🟢 Агрессивная, но обоснованная защита
`ArchaicFix.onConstruct` через `Class.forName` проверяет наличие Gilded Games Util с потоковым освещением и **намеренно крашит запуск** (`UnsupportedOperationException`), если найдено. Это жёсткий guardrail против несовместимой связки — хорошо для стабильности, хотя бросок исключения из обработчика события агрессивен. README и совместимость это документируют.

### 4.5 🟢 Отсутствие юнит-тестов
Ни одного теста (`*Test*.java` / groovy-тестов нет). Для модов Minecraft это **норма** — верификация идёт через `runClient`/`runServer`. Риск: регрессии ловятся только вручную/в игре.

---

## 5. Потенциальные риски и направления улучшений

1. **Завершить или удалить `ThreadedBlockTransformer`** (см. 4.1) — самый явный висячий кусок.
2. **Заменить `printStackTrace()` на логгер** в собственном коде (4.2).
3. **Документировать отключённую проверку версий** `doVersionCheck` (4.3) — оставить TODO/комментарий «почему отключено».
4. **Монолитный `Mixin` enum** — при дальнейшем росте можно разбить по группам (core/lighting/compat), но текущий вид читаем.
5. **`TargetedMod` дублирует логику `Loader.isModLoaded`** в отдельных местах (например, `ArchaicFix.preinit` проверяет `supernova`/`cubicchunks` вручную, хотя `Mixin.PHOSPHOR` уже делает `addExcludedMod`). Возможна рассинхронизация — стоит централизовать в `Mixin`.
6. **Экспериментальные опции по умолчанию выключены** (`cacheRecipes`, `betterThaumcraftHashing`, `raiseMaxRenderDistance`, `optimizeEntityTicking`) — правильно для стабильности, но их стоит периодически пересматривать.

---

## 6. Вердикт

Проект **высокого качества и хорошо структурирован** для своей категории (низкоуровневый мод-патчер):
- Чёткое разделение early/late загрузки.
- Декларативная, централизованная система миксинов с умной совместимостью.
- Продуманный движок освещения с оптимизациями по памяти/потокам.
- Богатый, задокументированный конфиг.

Основные замечания — **один крупный кусок мёртвого кода** (`ThreadedBlockTransformer`) и **разбросанные `printStackTrace`**; оба легко устранимы. Серьёзных архитектурных проблем не выявлено.

---

*Отчёт сгенерирован на основе статического анализа исходников ветки `arena/84512e4b-archaicfix` (состояние `v0.8.2`).*
