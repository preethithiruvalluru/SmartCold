@echo off
rem Starts the prediction service. The first time it installs the libraries and trains the model.
setlocal
cd /d "%~dp0"
where python >nul 2>nul || (echo Python was not found. See documentation\setup.md & pause & exit /b 1)
python -c "import sklearn, pandas, fastapi, uvicorn, joblib; assert sklearn.__version__ == '1.8.0'" >nul 2>nul
if errorlevel 1 (
  echo Downloading the Python libraries. This happens only the first time...
  python -m pip install --user --disable-pip-version-check -q -r requirements.txt
  if errorlevel 1 (echo The download failed. Check your internet connection. & pause & exit /b 1)
)
python predict.py --check >nul 2>nul
if errorlevel 1 (
  echo Training the model. This happens only the first time...
  python train_model.py
  if errorlevel 1 (echo The training failed. & pause & exit /b 1)
)
python -m uvicorn api:app --host 127.0.0.1 --port 8090
echo.
echo The prediction service has stopped.
pause
