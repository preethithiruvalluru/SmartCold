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
# Hosting platforms such as Render choose the port and tell it in PORT
CMD ["sh", "-c", "exec python -m uvicorn api:app --host 0.0.0.0 --port ${PORT:-8090}"]
