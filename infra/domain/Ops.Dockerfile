ARG PYTHON_IMAGE
FROM ${PYTHON_IMAGE}
RUN apt-get update && apt-get upgrade -y && rm -rf /var/lib/apt/lists/*
WORKDIR /ops
COPY --chmod=444 scripts/workflow-test-requirements.txt /ops/requirements.txt
COPY --chmod=444 scripts/domain-audit-requirements.txt /ops/database-requirements.txt
RUN pip install --no-cache-dir -r requirements.txt -r database-requirements.txt
COPY --chmod=444 scripts/database/bootstrap-admin.py /ops/bootstrap-admin.py
USER 10001:10001
ENTRYPOINT ["python3", "/ops/bootstrap-admin.py"]
