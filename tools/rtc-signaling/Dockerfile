FROM python:3.13-slim
WORKDIR /app
RUN pip install --no-cache-dir websockets==16.0
COPY server.py .
USER 65534:65534
ENV RTC_BIND=0.0.0.0
CMD ["python", "-B", "server.py"]
