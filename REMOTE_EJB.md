# Remote EJB для GlassFish

Подготовлена клиентская основа в TimeService и пример серверного EJB для одногруппника. Подключение выключено до согласования интерфейса и развёртывания сервера. Настоящий сетевой вызов пока не проверен: адрес, версия GlassFish и окончательный интерфейс одногруппника ещё неизвестны.

## Что уже есть

- Страница `http://localhost:8079/TimeService/ejb.html`.
- REST `GET /api/ejb/status` и `POST /api/ejb/calculate`.
- Общий интерфейс `com.example.ejb.CalculatorRemote` с методом `String calculate(String expression)`.
- Настоящий JNDI lookup и вызов метода интерфейса в `RemoteEjbRunner`.
- Таймаут вызова и сообщения об ошибках. При выключенном подключении возвращается HTTP 503; локальное вычисление вместо EJB не выполняется.
- Пример `CalculatorBean` с `@Stateless` и `@Remote` для GlassFish 7/8.

Это предлагаемый контракт для согласования. Если одногруппник выберет другой package, метод или тип результата, нужно изменить общий интерфейс и вызов в `RemoteEjbRunner`, затем пересобрать обе стороны.

## Общий контракт

```java
package com.example.ejb;

public interface CalculatorRemote {
    String calculate(String expression);
}
```

Обе стороны используют **одинаковый** интерфейс: имя пакета, имя класса, сигнатура метода и типы должны совпадать. Объявление `@Remote(CalculatorRemote.class)` находится на серверном bean, поэтому общий интерфейс не зависит от `javax.ejb` или `jakarta.ejb`.

## Что передать одногруппнику

После сборки основного проекта выполнить в его папке:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\prepare-ejb-contract.ps1
```

Скрипт использует API установленного GlassFish 8 только для компиляции примера, сервер не запускает. В `target/remote-ejb` появятся:

- `calculator-remote-api.jar` — общий интерфейс.
- `RemoteCalculator.jar` — готовый пример EJB для GlassFish 7/8. Включает интерфейс, `CalculatorBean` и класс вычисления `Calculator`.

Серверный исходник: `remote-ejb/server-example/CalculatorBean.java`. Пример предназначен для Jakarta EJB. Для старого GlassFish 5 понадобятся импорты `javax.ejb` и соответствующая API-библиотека.

Одногруппник может развернуть `RemoteCalculator.jar` на своём GlassFish через NetBeans либо командой из каталога GlassFish:

```text
asadmin deploy --name RemoteCalculator /путь/RemoteCalculator.jar
```

Нужно скопировать JNDI-имя из журнала развёртывания. Для примера ожидается:

```text
java:global/RemoteCalculator/CalculatorBean!com.example.ejb.CalculatorRemote
```

Если он упакует EJB в EAR, имя будет содержать ещё имя приложения. Значение из журнала сервера приоритетно.

## Как подключить твой клиент позже

В `config/ejb.properties` установить:

```properties
enabled=true
host=АДРЕС_КОМПЬЮТЕРА_ОДНОГРУППНИКА
port=3700
jndi.name=java:global/RemoteCalculator/CalculatorBean!com.example.ejb.CalculatorRemote
glassfish.home=C:/путь/к/совместимому/glassfish
java.executable=C:/путь/к/совместимому/jdk/bin/java.exe
bootstrap.modules=true
timeout.seconds=15
```

Порт 3700 — типичное значение IIOP, но одногруппник должен подтвердить свой порт. Это не HTTP-порт 8080 и не admin-порт 4848. Требуется сетевой доступ также к адресу, который сервер объявляет в IIOP-ссылке. Его GlassFish не должен объявлять недоступный клиенту `localhost` или внутреннее имя.

`glassfish.home` должен указывать на каталог с `lib/gf-client.jar`, `modules` и, для GlassFish 8, `lib/bootstrap`. Версия клиентских библиотек должна соответствовать версии сервера. Сейчас в примере указан уже установленный локальный GlassFish 8, но это ещё не подтверждает совместимость с сервером одногруппника. `java.executable` выбирается по требованиям этой версии GlassFish. Для GlassFish 7 может потребоваться `bootstrap.modules=false`; сверяться с его руководством клиента.

После настройки выполнить Run в NetBeans и открыть страницу Remote EJB. Ввести `2+4*7`. Успех должен дать ответ удалённого bean с результатом `30`. Если сервер требует аутентификацию, клиенту дополнительно потребуется настройка безопасности под этот сервер; пароли в этой заготовке не предусмотрены.

## Почему Tomcat остаётся на месте

Tomcat размещает веб-интерфейс твоей лабораторной. EJB-контейнер находится у одногруппника на GlassFish. Твой Tomcat не развёртывает `@Stateless` bean у себя.

Для каждого вызова приложение запускает короткоживущий Java-клиент с библиотеками GlassFish. Это отделяет его Jakarta/CORBA-библиотеки от Jersey и `javax.*` API текущего приложения. При истечении таймаута процесс клиента завершается. Для учебной демонстрации такой вариант прост; для частых производственных вызовов понадобился бы постоянно работающий клиент.

Схема вызова:

```text
Твой браузер → твой Tomcat → JNDI / IIOP → GlassFish одногруппника → CalculatorBean
```

Часть браузер → Tomcat использует REST только как интерфейс страницы. Вызов Tomcat → GlassFish — именно Remote EJB, а не HTTP-запрос к чужому калькулятору.

Официальное руководство: [GlassFish — разработка Java-клиентов](https://glassfish.org/docs/latest/application-development-guide.html). Для окончательной настройки следует выбрать документацию той версии, которая будет у одногруппника.
