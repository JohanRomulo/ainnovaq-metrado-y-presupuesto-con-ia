FROM python:3.11-slim

ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 fonts-dejavu-core fonts-liberation     && rm -rf /var/lib/apt/lists/*

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY app/ app/
COPY core/ core/
COPY models/v2/view_model.joblib models/v2/view_model.joblib
COPY models/v4/ models/v4/
COPY models/v5/ models/v5/

RUN useradd --system --create-home --uid 1001 ai && mkdir -p /app/data && chown -R ai /app
USER ai

EXPOSE 8000
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=3 \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://localhost:8000/health')"
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
