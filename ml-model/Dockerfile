FROM python:3.13-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY . .
# Trains the model, so the image is ready to use
RUN python train_model.py && python predict.py --check
RUN useradd --system smartcold
USER smartcold
EXPOSE 8090
CMD ["python", "-m", "uvicorn", "api:app", "--host", "0.0.0.0", "--port", "8090"]
