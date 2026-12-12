@echo off
setlocal EnableExtensions

REM Install the shared Python environment for all K12 agents.
cd /d "%~dp0"

echo.
echo [1/3] Checking Python...
where python >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Python 3.10 or newer was not found on PATH.
    goto :failed
)
python --version

if not exist "demo\studyProfile\requirements.txt" (
    echo [ERROR] Agent demo files are missing. Run this script from k12-agent.
    goto :failed
)

echo.
echo [2/3] Creating virtual environment...
if not exist ".venv\Scripts\python.exe" (
    python -m venv .venv
    if errorlevel 1 (
        echo [ERROR] Virtual environment creation failed.
        goto :failed
    )
    echo Virtual environment created.
) else (
    echo Reusing existing virtual environment.
)

set "VENV_PY=%~dp0.venv\Scripts\python.exe"

echo.
echo [3/3] Installing agent dependencies...
"%VENV_PY%" -m pip install --upgrade pip
if errorlevel 1 goto :failed

for %%D in (
    knowledgeSearch
    studyProfile
    resourcePlan
    resourceGenerator
    intelligentTutor
    effectEvaluation
    storybookGenerator
    animationGenerator
    gameQuizGenerator
    voiceCleaner
    contentCheck
) do (
    echo Installing %%D...
    "%VENV_PY%" -m pip install -r "demo\%%D\requirements.txt"
    if errorlevel 1 (
        echo [ERROR] Dependency installation failed for %%D.
        goto :failed
    )
)

echo.
echo Setup completed successfully.
echo Next: configure DEEPSEEK_API_KEY in .env, then run start_all.bat.
goto :finish

:failed
echo.
echo Setup did not complete. Review the error above and run again.

:finish
if /I not "%~1"=="--no-pause" pause
endlocal
