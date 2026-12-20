@echo off
setlocal
cd /d "%~dp0"
set "JAVA=%CD%\runtime\bin\javaw.exe"
if not exist "%JAVA%" set "JAVA=%CD%\runtime\bin\java.exe"
if not exist "%JAVA%" set "JAVA=javaw.exe"
if not exist "%CD%\SteelInstaller.jar" (
  echo 找不到 SteelInstaller.jar，请重新解压完整的安装器压缩包。
  pause
  exit /b 1
)
start "" "%JAVA%" -Xmx512m -jar "%CD%\SteelInstaller.jar"
