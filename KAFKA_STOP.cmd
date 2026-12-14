@echo off
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\kafka-stop.ps1"
if errorlevel 1 pause
