FROM python:3.13-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY . .
# One calculation thread: on a big shared machine the program would start one for every processor it sees,
# and they block each other. Unbuffered: messages appear in the log at once.
ENV OMP_NUM_THREADS=1 PYTHONUNBUFFERED=1
# Trains the model, so the image is ready to use
RUN python train_model.py && python predict.py --check
RUN useradd --system smartcold
USER smartcold
EXPOSE 8090
# Hosting platforms such as Render choose the port and tell it in PORT
CMD ["sh", "-c", "exec python -m uvicorn api:app --host 0.0.0.0 --port ${PORT:-8090}"]
