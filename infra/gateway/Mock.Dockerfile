ARG PYTHON_IMAGE
FROM ${PYTHON_IMAGE}
COPY --chmod=444 infra/gateway/mock.py /mock.py
USER 10001:10001
ENTRYPOINT ["python","/mock.py"]
