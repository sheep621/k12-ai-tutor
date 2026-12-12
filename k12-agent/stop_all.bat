@echo off
setlocal EnableExtensions EnableDelayedExpansion

REM Stop agent processes listening on ports 5000 through 5010.
set "PORTS=5000 5001 5002 5003 5004 5005 5006 5007 5008 5009 5010"
set "KILLED=0"

echo.
echo Stopping K12 agents...
for %%P in (%PORTS%) do (
    for /f "tokens=5" %%I in ('netstat -aon ^| findstr ":%%P " ^| findstr "LISTENING"') do (
        echo   Stopping port %%P, PID %%I
        taskkill /PID %%I /F >nul 2>nul
        set /a KILLED+=1
    )
)

if "!KILLED!"=="0" (
    echo No running agent processes were found.
) else (
    echo Stopped !KILLED! process(es).
)

if /I not "%~1"=="--no-pause" pause
endlocal
