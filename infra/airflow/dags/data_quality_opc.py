from datetime import datetime
from airflow import DAG
from airflow.operators.python import PythonOperator


def identify_issue(**context):
    context["ti"].xcom_push(key="issue", value={"dataset": "customer_profile", "rule": "null_check"})


def generate_fix(**context):
    issue = context["ti"].xcom_pull(key="issue")
    context["ti"].xcom_push(
        key="plan",
        value={"strategy": "fill_default", "target": issue.get("dataset"), "rule": issue.get("rule")},
    )


def apply_fix(**context):
    plan = context["ti"].xcom_pull(key="plan")
    context["ti"].xcom_push(key="result", value={"status": "SUCCESS", "plan": plan})


with DAG(
    dag_id="data_quality_opc",
    start_date=datetime(2024, 1, 1),
    schedule=None,
    catchup=False,
    tags=["calm", "phase1", "opc"],
) as dag:
    task_identify = PythonOperator(task_id="identify_issue", python_callable=identify_issue)
    task_plan = PythonOperator(task_id="generate_fix", python_callable=generate_fix)
    task_apply = PythonOperator(task_id="apply_fix", python_callable=apply_fix)

    task_identify >> task_plan >> task_apply

