@echo off
rem Lance les tests : .\run-tests.bat dans un terminal. Le code de sortie est non nul si un test echoue.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-tests.ps1"
