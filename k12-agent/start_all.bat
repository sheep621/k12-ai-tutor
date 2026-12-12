@echo off
setlocal EnableExtensions EnableDelayedExpansion

REM Start all eleven Flask agent services in separate command windows.
cd /d "%~dp0"

if not exist ".venv\Scripts\python.exe" (
    echo [ERROR] Missing .venv. Run setup_all.bat first.
    goto :finish
)

if not exist ".env" (
    echo [ERROR] Missing .env. Create it and set DEEPSEEK_API_KEY before starting agents.
    goto :finish
)

set "VENV_PY=%~dp0.venv\Scripts\python.exe"
set "DEEPSEEK_API_KEY="
for /f "usebackq eol=# tokens=1,* delims==" %%A in (".env") do (
    if not "%%A"=="" set "%%A=%%B"
)

if "!DEEPSEEK_API_KEY!"=="" (
    echo [WARN] DEEPSEEK_API_KEY is empty. Most agents will fall back or return 502.
)

echo.
echo Starting agents...
call :launch knowledgeSearch 5000
call :launch studyProfile 5001
call :launch resourcePlan 5002
call :launch resourceGenerator 5003
call :launch intelligentTutor 5004
call :launch effectEvaluation 5005
call :launch storybookGenerator 5006
call :launch animationGenerator 5007
call :launch gameQuizGenerator 5008
call :launch voiceCleaner 5009
call :launch contentCheck 5010
call :wait_health contentCheck 5010

echo.
echo Agents were started. Wait a few seconds, then open /health on ports 5000 through 5010.
goto :finish

:launch
set "PORT=%~2"
set "HOST=0.0.0.0"
echo   %~1 on port %~2
start "Agent: %~1 (port %~2)" /D "%~dp0demo\%~1" cmd /k ""%VENV_PY%" app.py"
exit /b 0

:wait_health
echo.
echo Checking %~1 health endpoint...
for /L %%I in (1,1,15) do (
    powershell -NoProfile -Command "try { $response = Invoke-RestMethod -Uri 'http://127.0.0.1:%~2/health' -TimeoutSec 2; if ($response.status -eq 'ok') { exit 0 }; exit 1 } catch { exit 1 }" >nul 2>nul
    if not errorlevel 1 (
        echo [OK] %~1 is ready on port %~2.
        exit /b 0
    )
    >nul 2>nul ping 127.0.0.1 -n 2
)
echo [WARN] %~1 did not become healthy on port %~2 within 15 seconds. Check its command window for details.
exit /b 1

:finish
if /I not "%~1"=="--no-pause" pause
endlocal
