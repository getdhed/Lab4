# Запуск клиента Remote EJB на Windows

Клиент отправляет выражение калькулятору на компьютере Назара и выводит результат в PowerShell. Текущий адрес сервера **`10.144.186.201:3700`**. Подключись к той же сети. Если адрес поменялся, возьми у Назара новый IPv4 и подставь его в команды ниже.

## 1. Подготовь Java и библиотеки

Установи или распакуй **JDK 21**, затем распакуй полный архив **GlassFish 8.0.5**. На втором компьютере GlassFish используется как набор клиентских библиотек. Сервер уже запускается у Назара.

- [Скачать JDK 21](https://docs.aws.amazon.com/corretto/latest/corretto-21-ug/downloads-list.html)
- [Скачать GlassFish 8.0.5](https://github.com/eclipse-ee4j/glassfish/releases/tag/8.0.5)

## 2. Скачай клиент

Открой PowerShell и клонируй ветку. Для этого нужен Git и доступ к репозиторию:

```powershell
git clone --branch codex/ejb-client https://github.com/getdhed/Lab4.git
cd Lab4
```

Если репозиторий уже есть, перейди в его папку и обнови ветку:

```powershell
git fetch origin
git switch codex/ejb-client
git pull --ff-only origin codex/ejb-client
```

## 3. Отправь запрос

Подставь свои пути в первые две строки. В папке GlassFish должны быть `lib\gf-client.jar` и `modules`, а в папке JDK — `bin\javac.exe`. Выполни в папке `Lab4`:

```powershell
$glassfish = 'D:\devTools\glassfish8\glassfish'
$jdk = 'D:\devTools\jdk-21'
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\ejb-client\run.ps1 -ServerHost 10.144.186.201 -Expression '2+4*7' -GlassFishDir $glassfish -JdkDir $jdk -TimeoutSeconds 60
```

При успешном вызове получишь:

```text
Remote EJB 10.144.186.201:3700
2+4*7 = 30
```

Чтобы проверить другое выражение, поменяй значение `-Expression` и оставь одинарные кавычки. Скрипт сам собирает Java-клиент, находит `CalculatorBean` через JNDI и вызывает его метод `calculate` по RMI-IIOP на порту 3700.

## Если запрос не проходит

```powershell
Test-NetConnection 10.144.186.201 -Port 3700
```

При `TcpTestSucceeded = False` сверь IP и подключение к сети, затем попроси Назара проверить запуск GlassFish и доступ к порту. При `True` и ошибке вызова отправь ему вывод скрипта целиком.

## Как снова запустить сервер на компьютере Назара

Подключи оба компьютера к сети, в которой они видят друг друга. Передай клиенту актуальный IPv4-адрес этого компьютера из `ipconfig`. Команды для GlassFish при установке в `C:\GlassFish8\glassfish8\glassfish`:

```powershell
$asadmin = 'C:\GlassFish8\glassfish8\glassfish\bin\asadmin.bat'
$env:AS_JAVA = (Resolve-Path '.\runtime\ejb-jdk21\jdk21.0.13_1').Path
& $asadmin start-domain domain1
& $asadmin list-applications
```

Если `RemoteCalculator` ещё не развёрнут, собери проект и запусти из его корня:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\prepare-ejb-contract.ps1
& $asadmin deploy --name RemoteCalculator (Resolve-Path '.\target\remote-ejb\RemoteCalculator.jar').Path
```

Журнал GlassFish находится в `domains/domain1/logs/server.log`.
