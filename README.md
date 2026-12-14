# Лабораторная работа 4

Вариант 1: арифметические выражения без скобок. Выполнены обе части методички: REST-сервис и WebSocket с обращением к REST по HTTP.

Добавлена Kafka 4.2.2: [обмен сообщениями](http://localhost:8079/TimeService/kafka.html). Настройка брокера и распределение ролей на пятерых описаны в [KAFKA.md](KAFKA.md).

Текущая сетевая схема: брокер и producer на этом ноутбуке, consumer у Юры. Актуальные адреса и инструкция: [KAFKA_YUREC.md](KAFKA_YUREC.md).

Подготовлена основа [Remote EJB](http://localhost:8079/TimeService/ejb.html) для вызова GlassFish одногруппника. Контракт, серверный пример и дальнейшая настройка: [REMOTE_EJB.md](REMOTE_EJB.md). Подключение пока выключено.

## Запуск в NetBeans

1. Выбрать **File → Open Project** и открыть папку `Lab4`, в которой находится `pom.xml`.
2. Выделить проект **Lab4 Variant 1 - TimeService** в списке Projects.
3. Нажать **F6** или выбрать правой кнопкой **Run**. Проект собирается, WAR копируется в локальный Tomcat, сервер запускается, открывается браузер. При локальных настройках Kafka автоматически запускается демонстрационный брокер; при адресе общего брокера отдельная локальная Kafka не запускается.
4. Открыть [главную страницу](http://localhost:8079/TimeService/), если браузер не открылся автоматически.

Если в NetBeans уже назначен другой Main Project, использовать правую кнопку на проекте лабораторной → Run либо назначить эту лабораторную Main Project.

Для **Clean and Build** использовать меню проекта. Готовый архив: `target/TimeService.war`.
Зависимости Jersey и API перечислены в `pom.xml`; добавлять JAR вручную не нужно.

Проверено в установленном NetBeans 31. Приложение компилируется для Java 17 и запускается на отдельном JDK 17. Менять JDK самой IDE не требуется. Debug Project отдельно не настроен.

## Запуск без IDE

Дважды щёлкнуть `START.cmd`. Для остановки — `STOP.cmd`.

Либо в PowerShell из папки проекта:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\run.ps1 -OpenBrowser
```

Первичная установка при необходимости выполняется `scripts/setup.ps1`. Она загружает официальный Amazon Corretto JDK 17 и Apache Tomcat 9.0.111, сверяет SHA-256 и SHA-512 и распаковывает их в `runtime`. Установка в Program Files и права администратора не нужны. Существующие Tomcat 11 и GlassFish не используются.

Maven берётся из установленного NetBeans: `C:\Program Files\Apache NetBeans\java\maven`. При другом расположении NetBeans нужно поправить этот путь в `scripts/build.ps1` или добавить Maven в PATH.

Библиотеки Maven хранятся в `.m2/repository` внутри проекта. После первой успешной сборки зависимости для обычного запуска уже доступны локально. Папки `runtime` и `.m2` нужны для запуска на этом компьютере; при их удалении потребуется интернет для повторной загрузки.

## Что показать на защите

1. На главной странице ввести `2+4*7`: результат **30**.
2. Ввести `20/5*2`: **8**. Операции одинакового приоритета выполняются слева направо.
3. Ввести `0.1+0.2`: **0.3**. Ввести `1/0`: сообщение об ошибке.
4. Открыть [REST-сервис времени](http://localhost:8079/TimeService/api/time).
5. Открыть [ответ калькулятора в JSON](http://localhost:8079/TimeService/api/calculate?expression=2%2B4*7).
6. Открыть [WebSocket-клиент](http://localhost:8079/TimeService/websocket/chat.xhtml). Отправить `2+4*7`, `time`, `dol`, `eu`, `rate` и обычный текст.
7. Открыть WebSocket-клиент во второй вкладке: ответы видны обоим клиентам, как в примере чата.

Адрес второй части точно как в методичке также поддерживается: [examples/websocket/chat.xhtml](http://localhost:8079/examples/websocket/chat.xhtml). Скрипт запуска копирует скомпилированные `ChatAnnotation.class` и `CalculatorClient.class` в `examples/WEB-INF/classes/websocket/chat`, а клиентскую страницу — в `examples/websocket`.

При ручном составлении URL знак `+` кодируется как `%2B`, иначе параметры HTTP преобразуют его в пробел. Форма делает это автоматически.

## Код по методичке

| Элемент задания | Файл |
| --- | --- |
| Пример REST текущего времени | `src/main/java/com/example/service/TimeResource.java` |
| Jersey, сканирование `com.example.service`, адрес `/api/*` | `src/main/webapp/WEB-INF/web.xml` |
| Калькулятор варианта 1 | `Calculator.java`, `CalculatorResource.java` в пакете `com.example.service` |
| Сервер WebSocket, Guest, connections, события, очередь, рассылка | `src/main/java/websocket/chat/ChatAnnotation.java` |
| Обращение WebSocket к REST | `src/main/java/websocket/chat/CalculatorClient.java` |
| Клиент Chat и Console из методички | `src/main/webapp/websocket/chat.xhtml` |

Две версии `ChatAnnotation` из методички объединены в один класс: сохранена очередь отправки из первого примера, добавлена команда `time` из второго и вычисление варианта 1. Значения валют `2.86`, `3.26`, `0.0` оставлены учебными константами; это не актуальные курсы. Команда `rate` показывает `0.0`, обычный текст рассылается как в примере чата.

В исходном тексте исправлены слитные слова и повторяющиеся импорты. В клиенте `textContent` используется для безопасного вывода сообщения, а путь подключения определяется по контексту приложения. Создание соединения перенесено на `DOMContentLoaded`, чтобы элементы страницы уже существовали.

Tomcat настроен на HTTP 8079, служебный порт остановки 8078 и часовой пояс Europe/Minsk. В `server.xml` порт 8080 встречается также в комментариях: рабочий HTTP Connector заменён на 8079, служебному порту оставлен отдельный номер.

Операции: `+`, `-`, `*`, `/`, отрицательные и десятичные числа через точку, пробелы. Скобки, степень и запятая не поддерживаются. Деление использует 16 значащих цифр (`MathContext.DECIMAL64`). Максимальная длина — 500 символов. JavaScript `eval` и движок исполнения Java-кода не используются.

ZooKeeper, база данных и GlassFish этой лабораторной не требуются.

## Проверки и отчёт

Тесты калькулятора запускаются при сборке Maven. Сквозная проверка на запущенном сервере:

```powershell
node scripts/check.mjs
```

Для неё нужен Node.js 22 или новее с глобальным WebSocket; для самого приложения Node.js не нужен. Результат проверки записывается в `test-results/integration.json`. Журналы Tomcat: `runtime/apache-tomcat-9.0.111/logs/catalina.ГГГГ-ММ-ДД.log` и `localhost.ГГГГ-ММ-ДД.log`.

Отчёт по выполненной работе и ответы на контрольные вопросы: `REPORT.md`.

Официальные источники: [совместимость версий Tomcat](https://tomcat.apache.org/whichversion.html), [архив Tomcat 9.0.111](https://archive.apache.org/dist/tomcat/tomcat-9/v9.0.111/), [JDK 17 Corretto](https://docs.aws.amazon.com/corretto/latest/corretto-17-ug/downloads-list.html).
