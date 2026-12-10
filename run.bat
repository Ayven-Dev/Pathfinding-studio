@echo off
rem Lance l'application : double-clic, ou .\run.bat dans un terminal.
rem Windows bloque par defaut les scripts PowerShell ; ce fichier leve le blocage pour run.ps1 seulement.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run.ps1"
if errorlevel 1 pause
