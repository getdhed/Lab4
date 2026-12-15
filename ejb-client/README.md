# REMOTE EJB

Клиент для Windows вызывает `CalculatorRemote.calculate` на GlassFish и печатает ответ сервера. Для этого нужны JDK 21, библиотеки из распакованного GlassFish 8.0.5 и сетевой доступ к компьютеру с запущенным EJB. GlassFish запускается на компьютере, где развёрнут `RemoteCalculator`.

[Скачать JDK 21](https://docs.aws.amazon.com/corretto/latest/corretto-21-ug/downloads-list.html) · [Скачать GlassFish 8.0.5](https://github.com/eclipse-ee4j/glassfish/releases/tag/8.0.5)

## На втором компьютере

Если репозиторий уже клонирован, выполни в его папке:

```powershell
git fetch origin
git switch codex/ejb-client
```

Для нового клона нужен доступ к репозиторию на GitHub:

```powershell
git clone --branch codex/ejb-client https://github.com/getdhed/Lab4.git
cd Lab4
```

Впиши актуальный IP компьютера с GlassFish и свои пути. `-GlassFishDir` указывает на папку с `lib` и `modules`. Если `JAVA_HOME` уже указывает на JDK 21, параметр `-JdkDir` можно опустить.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\ejb-client\run.ps1 -ServerHost 192.168.1.5 -Expression '2+4*7' -GlassFishDir 'D:\devTools\glassfish8\glassfish' -JdkDir 'D:\devTools\jdk-21'
```

```text
Remote EJB 192.168.1.5:3700
2+4*7 = 30
```

Скрипт собирает клиент из `CalculatorRemote.java` и `RemoteEjbRunner.java`. Клиент находит bean по имени `java:global/RemoteCalculator/CalculatorBean!com.example.ejb.CalculatorRemote` и вызывает его через RMI-IIOP. По умолчанию используется порт 3700. Другой порт можно передать как `-Port`.

## На компьютере с сервером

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

При таймауте проверь доступность IIOP с клиентского компьютера, подставив актуальный IP сервера:

```powershell
Test-NetConnection 192.168.1.5 -Port 3700
```

При `TcpTestSucceeded = False` проверь адрес и видимость компьютеров в сети. Если Windows блокирует входящее соединение, на сервере можно разрешить TCP 3700 с IP второго компьютера. Выполни в PowerShell от администратора, подставив свои адреса:

```powershell
New-NetFirewallRule -DisplayName 'Lab4 Remote EJB' -Direction Inbound -Action Allow -Protocol TCP -LocalPort 3700 -LocalAddress 192.168.1.5 -RemoteAddress 192.168.1.20
```

При `TcpTestSucceeded = True` и ошибке вызова смотри вывод клиента и журнал `domains/domain1/logs/server.log`. Полная проверка заканчивается строкой с результатом вычисления.
