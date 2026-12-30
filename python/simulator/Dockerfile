FROM python:3.13-slim
WORKDIR /app
COPY simulator/requirements.txt ./requirements.txt
RUN pip install --no-cache-dir -r requirements.txt && useradd --system --uid 10001 app && mkdir /state && chown app /state
COPY simulator/simulator ./simulator
COPY simulator/check_state.py ./check_state.py
USER 10001
ENV SIMULATOR_STATE_PATH=/state/simulator.json
CMD ["python", "check_state.py"]
