Typography and buttons are separated into individual styles. The project utilizes styles from both XML and Jetpack Compose.

Typography link: https://www.figma.com/file/vgXV7x2v20vJajc7clYJ7a/Mobile-Design-System?node-id=1587%3A54&t=0D7rA21FfRyKOF1l-1

Buttons link: https://www.figma.com/file/vgXV7x2v20vJajc7clYJ7a/Mobile-Design-System?node-id=1588%3A59&t=0D7rA21FfRyKOF1l-1

Key points for non-Compose styles:

Text styles are located in the design_system file (android-anytype/core-ui/src/main/res/values/design_system.xml).
Example: TextView.ContentStyle.Headline.Title

Button styles are also located in the design_system file.
Example: Button.Primary.Medium

Custom buttons are defined in the DesignSystemButtons class within the core-ui module.
Example: ButtonPrimaryXSmall

Key points for Compose styles:

Typography is found in the TypographyCompose.kt class within the core-ui module.
Example: BodyCalloutMedium

Composable button templates are also located in the DesignSystemButtons class within the core-ui module.
Example: ButtonPrimary

All previews can be viewed through the Sample app, DesignSystemActivity.

## Неделя и обсуждения на Android

Размеры зон нажатия и отступов заданы в dp, размеры текста и межстрочные интервалы — в sp. Типографика берётся из [TypographyCompose.kt](../core-ui/src/main/java/com/anytypeio/anytype/core_ui/views/TypographyCompose.kt). Для текста, значков, фона и разделителей используются ресурсы темы. Светлая и тёмная темы должны сохранять одну и ту же геометрию.

### Неделя

- [CalendarWeekToolbar](../core-ui/src/main/java/com/anytypeio/anytype/core_ui/widgets/dv/board/CalendarWeekToolbar.kt) выравнивает диапазон по левому краю. Справа собраны стрелка предыдущей недели, округлая кнопка «Сегодня» и стрелка следующей недели. В языках с письмом справа налево порядок зеркальный. Минимальная высота строки и зон нажатия — 48 dp. Поля строки в начале и конце — 16 и 8 dp, размер стрелок — 18 dp. Диапазон использует `Title2` (15/20) и может занимать до трёх строк. Кнопка «Сегодня» использует `BodyCalloutMedium` (15/22) и занимает не более 96 dp по ширине, оставляя место для диапазона.
- `CalendarDayHeader` используется в [колонке](../core-ui/src/main/java/com/anytypeio/anytype/core_ui/widgets/dv/board/BoardColumnContent.kt) и в [режиме с дорожками](../core-ui/src/main/java/com/anytypeio/anytype/core_ui/widgets/dv/board/BoardSwimlanesScreen.kt). Минимальная высота — 40 dp. Дата использует `Title2` (15/20), счётчик справа — `Caption1Regular` (13/18). Счётчик появляется после загрузки при ненулевом количестве. Фон текущей даты занимает только строку текста с полями 8 dp по горизонтали и 4 dp по вертикали. Форма — капсула, цвет — `shape_secondary`. У каждой даты есть семантика заголовка.
- Колонки 280 dp примыкают друг к другу. Границу между соседними днями отмечает линия 1 dp цвета `shape_tertiary`. У последней колонки нет правой рамки. Карточки используют `BoardCardItem` и отступы Канбана внутри колонок.
- Для редактируемого свойства даты слева первой стоит колонка «Без даты». Стрелки сохраняют горизонтальную позицию на том же дне недели при смене диапазона. «Сегодня» один раз прокручивает к текущей дате, после чего обновления карточек не возвращают прокрутку. При загрузке новой недели заголовки дорожек остаются на месте, пока не придут карточки нового диапазона.

### Полноэкранный встроенный вид

- [Заголовок вида](../app/src/main/res/layout/layout_object_set_header.xml) сохраняет крупное название запроса или коллекции. При раскрытии встроенного блока появляется подпись «Встроено · Название объекта». Она показывает имя объекта, из которого открыли блок. Для объекта без имени применяется локализованное «Без названия».
- Подпись использует `TextView.UXStyle.Captions.1.Regular` (13/18) и `text_secondary`. Она выровнена по началу заголовка, занимает одну строку с многоточием и располагается в 4 dp над заголовком. Поля группы — 20 dp по краям.
- Подпись использует существующий верхний отступ заголовка фиксированной высоты. Обычно это 32 dp, со значком — 12 dp, с изображением или обложкой — 10 dp. Если высоты не хватает, подпись скрывается целиком. Заголовок и содержимое ниже сохраняют положение.

### Обсуждения и быстрый ответ

- [SpaceDiscussionsScreen](../app/src/main/java/com/anytypeio/anytype/ui/discussions/SpaceDiscussionsScreen.kt) использует верхнюю панель высотой от 56 dp и зоны действий 48 dp. Заголовок экрана, вкладки и заголовки источников используют `Title1` (17/24). Вкладки «Входящие», «Отправленные» и «Все» имеют семантику выбора. Поиск раскрывается под вкладками и получает фокус.
- При первом открытии каждой вкладки лента начинается сверху. Верхний отступ служит первой стабильной строкой списка, поэтому новые группы при загрузке появляются над прежними. После прокрутки Compose сохраняет видимую строку по её ключу, а позицию каждой вкладки хранит её `LazyListState`.
- `DiscussionSourceHeader` отделяет группы по источнику. У заголовка минимальная высота 48 dp, у иконки объекта — 22 dp. В `DiscussionFeedEntry` аватар 30 dp находится рядом с общей колонкой сообщения. Имя автора использует `Caption1Medium` (13/18), время и превью цитаты — `Caption1Regular` (13/18), текст сообщения — `BodyCalloutRegular` (15/22).
- `QuickReply` раскрывается под выбранным сообщением и получает фокус. Поле растёт от одной до четырёх строк, использует `BodyCalloutRegular` (15/22), рамку 1 dp, радиус 24 dp и минимальную высоту 48 dp. У кнопки отправки зона 48 dp и значок 32 dp. Отправка доступна с непустым черновиком и блокируется на время запроса.
- `QuickReplyQuote` показывает автора и одну строку текста или названия вложения. Цитату отмечает линия 2 × 32 dp цвета `control_accent`. Нажатие на цитату открывает исходное сообщение. Кнопка с зоной 48 dp отсоединяет цитату и сохраняет черновик. [SpaceDiscussionsViewModel](../app/src/main/java/com/anytypeio/anytype/ui/discussions/SpaceDiscussionsViewModel.kt) очищает черновик после подтверждённой отправки и сохраняет его при ошибке.
