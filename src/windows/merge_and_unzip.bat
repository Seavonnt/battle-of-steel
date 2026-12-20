@echo off
setlocal
cd /d "%~dp0"
echo 合并分卷...
copy /b "BattleOfSteel-windows-v1.3.23.zip.partaa"+"BattleOfSteel-windows-v1.3.23.zip.partab"+"BattleOfSteel-windows-v1.3.23.zip.partac" "BattleOfSteel-windows-v1.3.23.zip" >nul
if errorlevel 1 (echo 合并失败，请确认所有分卷在同一目录。& pause & exit /b 1)
echo 解压...
powershell -NoProfile -ExecutionPolicy Bypass -Command "Expand-Archive -LiteralPath 'BattleOfSteel-windows-v1.3.23.zip' -DestinationPath '.' -Force"
if errorlevel 1 (echo 解压失败，请尝试用 7-Zip 手动解压。& pause & exit /b 1)
echo 完成。请进入 钢铁战役 文件夹双击 启动钢铁战役.bat
pause
