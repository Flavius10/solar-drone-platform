# Build context: the repository root. One image, two services (soiling on 8081, defect on 8082).
FROM python:3.11-slim
RUN apt-get update && apt-get install -y --no-install-recommends libgl1 libglib2.0-0 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY ai-engine/requirements-serve.txt .
RUN pip install --no-cache-dir -r requirements-serve.txt
COPY ai-engine/src src
# models are mounted at /app/models (not baked into the image)
ENV PYTHONUNBUFFERED=1
ARG SERVICE=defect_detection
ENV SERVICE=${SERVICE}
# --http h11: the httptools parser drops the multipart body when the Java client sends "Upgrade: h2c" (-> 422 "file required")
CMD ["sh", "-c", "cd /app/src/${SERVICE} && uvicorn serve:app --http h11 --host 0.0.0.0 --port ${PORT:-8082}"]
