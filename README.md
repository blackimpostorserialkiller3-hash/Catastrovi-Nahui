# Catastrophes (Forge 1.20.1)

Мод про катастрофы. Чёрная дыра стоит отдельно от сюжета, а сюжет такой:

1. Дни 0-6. Рядом с игроком появляются гости из других вселенных (Лоскут, Помеха, Эхо, Штрих). ПКМ по гостю даёт 1-2 Осколка реальности и подсказку. Чем ближе седьмой день, тем тревожнее реплики.
2. День 7 (настраивается). Появляются малые разломы. Они нестабильны: пульсируют, дёргаются, иногда вспыхивают и отбрасывают. Рядом с ними вешаются Разрывная болезнь (рандомные телепорты и урон) и случайный дебафф: тошнота, слабость, замедление, тьма, голод, слепота.
3. Через день после этого, ночью, в небе открывается гигантский разлом (в 60 блоках от случайного игрока, высоко над землёй). Он засасывает блоки с земли, рвёт с поверхности целые куски мира, которые поднимаются и зависают островами, бьёт молниями. Через 15 секунд из него спускается Разломный Колосс (босс).
4. Победа над боссом закрывает разлом и завершает сюжет. Босс роняет Сердце разлома, Осколки реальности и незеритовый лом.

Чёрная дыра существует сама по себе: ядро из креатива или команда. Она растёт, затягивает мобов, предметы и игроков, вырывает блоки (они летят по спирали и исчезают в ней), трясёт камеру, в конце схлопывается взрывом.

## Предметы

| Предмет | Для чего |
|---|---|
| Осколок реальности | Дают гости и босс. 3 осколка + жемчуг Края + золотой слиток = Талисман стабильности |
| Талисман стабильности | Пока лежит в инвентаре: иммунитет к эффектам малых разломов, чёрная дыра и босс тянут вдвое слабее |
| Сердце разлома | Трофей за босса |
| Ядро чёрной дыры, Семя малого разлома, Семя гигантского разлома | Тестовые предметы, ПКМ по блоку |
| Яйца призыва | Гость и Разломный Колосс |

## Команды (нужны права оператора)

- `/catastrophe blackhole [x y z]`
- `/catastrophe smallrift [x y z]`
- `/catastrophe giantrift`
- `/catastrophe visitor`
- `/catastrophe story status | reset | start small | start giant`

Если босса убить от яйца призыва, сюжет не завершается. Сюжет завершает только босс, вышедший из разлома.

## Конфиг

`config/catastrophes-common.toml` (появится после первого запуска): день малых разломов, задержка гигантского разлома, шанс гостей, скорость высасывания блоков, лимит летящих блоков (по умолчанию 450), здоровье босса, радиус и время жизни чёрной дыры, `blockDamage = false` отключает разрушение мира.

## Сборка jar

Нужна только Java 17.

```
./gradlew build
```

Готовый файл: `build/libs/Catastrophes 1.0.0.jar`. Первая сборка скачивает Forge и Minecraft, это несколько минут и нужен интернет. На Windows: `gradlew.bat build`.

Без установки Java: залей папку в репозиторий на GitHub. Workflow `.github/workflows/build.yml` соберёт jar сам, он будет во вкладке Actions в артефакте «Catastrophes jar».

Для запуска из IDE: `./gradlew genIntellijRuns` (IntelliJ) или `./gradlew genEclipseRuns`, потом запуск `runClient`.

## Свои персонажи вместо гостей

Гости оригинальные. Чтобы сделать из них конкретных персонажей, замени картинки `src/main/resources/assets/catastrophes/textures/entity/visitor_0.png ... visitor_3.png` своими скинами 64x64 (формат обычного скина Minecraft, руки по 4 пикселя) и имена в `assets/catastrophes/lang/*.json` (`entity.catastrophes.visitor.0` и так далее). Это можно сделать и ресурспаком без пересборки.

## Что не проверено

Проект не компилировался и не запускался: в среде, где он писался, нет доступа к серверам Forge и Mojang. Синтаксис Java проверен, JSON валиден, текстуры сгенерированы скриптами из `tools/`. Все названия классов и методов Minecraft взяты по памяти для 1.20.1 с официальными маппингами, поэтому первая сборка может показать ошибки компиляции, их надо будет поправить. Числа баланса (скорость притяжения, радиусы, здоровье босса, темп высасывания блоков) подобраны на глаз, не подгонялись в игре.

## Final battle "Падение Колосса"

Stages: Колосс → Двойник → Парад миров → Побег → Лицо → Парад мёртвых → Тихая комната → Конец света → Сердце разлома → Забвение → FNF-финал.
Bad ending «Тишина» (world erase, Hunter, rollback to day 0 for loaded chunks) and good ending «Распад».

Commands (op): `/catastrophe battle start [stage]`, `/catastrophe battle stage <stage>`, `/catastrophe battle abort`, `/catastrophe fnf`, `/catastrophe restore` (puts erased chunks back).

FNF: chart is `assets/catastrophes/fnf/chart.json`; drop a new Codename chart into `config/catastrophes/fnf-chart.json` to override without rebuilding.
Client config: `fnfOffsetMs`, `desktopOverlay` (F10 closes the desktop window), `useSystemUserName`, `fnfDownscroll`, `fnfVolume`.

**Stability note:** `desktopOverlay` is experimental and is disabled by default. The desktop window now requests a Minecraft-compatible OpenGL 3.2 core context, keeps its own LWJGL capabilities, composites with a core-profile shader, and restores Minecraft's main context in a `finally` path. Initialization or rendering failures disable the overlay and leave the Colossus inside the FNF screen. Keep it disabled if your graphics driver or window-management mods still cause native instability. If a custom chart in `config/catastrophes/fnf-chart.json` is malformed, the mod now falls back to the bundled chart and writes the reason to `latest.log`.

### Cinematics (client, `CineOverlay` + `FxOverlay`)

Every stage change is a cut: a stage-specific cover effect (glitch, iris, rift sweep, glass crack, heartbeat, falling curtain, CRT switch-off), the stage switches at the middle of the cover, then a letterboxed Russian title card with the stage name. The server sends one `Packets.Cine(kind, ticks, accent, arg)` per effect, so new effects are one `case` in `CineOverlay`.

Bad ending «Тишина» now plays out in the overworld (the fight itself is in the Rift dimension): the Colossus says «Тишина.», the screen switches off like a TV, the ghosts wake up in the erased overworld around where the Colossus first appeared, the Hunter talks, and on «да» the rollback plays with a full rewind overlay: spinning clock, day counter counting down to 0, tape noise, speed lines, restoration progress bar, whiteout. Rewind length is `SilenceEnding.REWIND_TICKS` (client constant must match).

Chase («Не оглядывайся»): violet concrete slabs with hanging chains and soul lanterns; the Colossus drags a white halo and swaying grey chains of dust particles behind the wall.

FNF arena is a concept pass: navy sky, big pink planet with white track arcs (from the hand drawn sketch), and a spinning vortex behind the stage whose speed, colour and glow follow the song phase and the hits. Layout (player left, Colossus right) was not changed.

Preview without a fight (op): `/catastrophe cine <glitch|iris|rift|shatter|pulse|drop|rise|tvoff|tvon|rewind|stop>` and `/catastrophe cine card <stage>`. Client config `screenShake` and `flashStrength` (0..1) tone down shake and white flashes.

Nothing here has been verified in a live in-game session yet.
