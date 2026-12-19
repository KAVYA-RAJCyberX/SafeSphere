FROM python:3.11-slim

WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends libglib2.0-0 libgomp1 && rm -rf /var/lib/apt/lists/* \
    && groupadd -r safesphere && useradd -r -g safesphere -d /app safesphere

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY . .
RUN chown -R safesphere:safesphere /app
USER safesphere

ENV PYTHONPATH=/app:/app/src
CMD ["python", "verify_phase4.py"]
