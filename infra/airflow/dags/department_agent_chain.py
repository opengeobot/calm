from datetime import datetime
from airflow import DAG
from airflow.operators.python import PythonOperator


def start_chain(**context):
    context["ti"].xcom_push(key="chain_context", value={"chain_id": "CHAIN-001", "status": "STARTED"})


def route_data_quality(**context):
    chain_context = context["ti"].xcom_pull(key="chain_context")
    context["ti"].xcom_push(
        key="quality_result",
        value={"chain_id": chain_context["chain_id"], "opc": "data_quality_opc", "status": "DONE"},
    )


def route_metric_definition(**context):
    quality_result = context["ti"].xcom_pull(key="quality_result")
    context["ti"].xcom_push(
        key="metric_result",
        value={"chain_id": quality_result["chain_id"], "opc": "metric_definition_opc", "status": "DONE"},
    )


def route_permission_audit(**context):
    metric_result = context["ti"].xcom_pull(key="metric_result")
    context["ti"].xcom_push(
        key="permission_result",
        value={"chain_id": metric_result["chain_id"], "opc": "permission_audit_opc", "status": "DONE"},
    )


def finish_chain(**context):
    permission_result = context["ti"].xcom_pull(key="permission_result")
    context["ti"].xcom_push(
        key="chain_result",
        value={
            "chain_id": permission_result["chain_id"],
            "status": "SUCCESS",
            "steps": ["data_quality_opc", "metric_definition_opc", "permission_audit_opc"],
        },
    )


with DAG(
    dag_id="department_agent_chain",
    start_date=datetime(2024, 1, 1),
    schedule=None,
    catchup=False,
    tags=["calm", "phase2", "department_agent"],
) as dag:
    task_start = PythonOperator(task_id="start_chain", python_callable=start_chain)
    task_quality = PythonOperator(task_id="route_data_quality", python_callable=route_data_quality)
    task_metric = PythonOperator(task_id="route_metric_definition", python_callable=route_metric_definition)
    task_permission = PythonOperator(task_id="route_permission_audit", python_callable=route_permission_audit)
    task_finish = PythonOperator(task_id="finish_chain", python_callable=finish_chain)

    task_start >> task_quality >> task_metric >> task_permission >> task_finish
