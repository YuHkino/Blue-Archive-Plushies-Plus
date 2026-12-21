@echo off
setlocal
pushd "%~dp0..\.." || exit /b 1
if not exist ".venv\Scripts\pythonw.exe" (
    echo BAPP Studio: install the virtual environment first. See tools\bapp-studio\README.md
    pause
    popd
    exit /b 1
)
set "TEMP=%CD%\.dev-cache\temp"
set "TMP=%TEMP%"
set "TMPDIR=%TEMP%"
if not exist "%TEMP%" mkdir "%TEMP%"
start "BAPP Studio" ".venv\Scripts\pythonw.exe" -B "tools\bapp-studio\main.py"
popd
endlocal
