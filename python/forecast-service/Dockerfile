FROM python:3.13-slim
WORKDIR /app
RUN useradd --system --uid 10001 app
COPY forecast-service/main.py ./main.py
USER 10001
CMD ["python", "main.py"]
