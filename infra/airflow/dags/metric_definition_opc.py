from datetime import datetime
from airflow import DAG
from airflow.operators.python import PythonOperator


def load_metric_context(**context):
    context["ti"].xcom_push(
        key="metric_context",
        value={"metric": "gmv", "owner": "data-governance", "current_version": "v1.0.0"},
    )


def propose_metric_definition(**context):
    payload = context["ti"].xcom_pull(key="metric_context")
    context["ti"].xcom_push(
        key="metric_plan",
        value={"metric": payload["metric"], "version": "v1.0.1", "changes": ["clarify null handling"]},
    )


def publish_metric_definition(**context):
    plan = context["ti"].xcom_pull(key="metric_plan")
    context["ti"].xcom_push(
        key="metric_result",
        value={"status": "SUCCESS", "published_version": plan["version"], "metric": plan["metric"]},
    )


with DAG(
    dag_id="metric_definition_opc",
    start_date=datetime(2024, 1, 1),
    schedule=None,
    catchup=False,
    tags=["calm", "phase2", "opc"],
) as dag:
    task_load = PythonOperator(task_id="load_metric_context", python_callable=load_metric_context)
    task_propose = PythonOperator(task_id="propose_metric_definition", python_callable=propose_metric_definition)
    task_publish = PythonOperator(task_id="publish_metric_definition", python_callable=publish_metric_definition)

    task_load >> task_propose >> task_publish
