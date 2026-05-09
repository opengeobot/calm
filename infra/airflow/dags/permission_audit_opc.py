from datetime import datetime
from airflow import DAG
from airflow.operators.python import PythonOperator


def collect_permission_request(**context):
    context["ti"].xcom_push(
        key="permission_request",
        value={"ticket_id": "PRM-1001", "resource": "bi.dataset.gmv", "risk_level": "HIGH"},
    )


def check_policy_chain(**context):
    request = context["ti"].xcom_pull(key="permission_request")
    context["ti"].xcom_push(
        key="policy_result",
        value={"ticket_id": request["ticket_id"], "approved": True, "approver": "security_reviewer"},
    )


def finalize_permission_audit(**context):
    policy_result = context["ti"].xcom_pull(key="policy_result")
    context["ti"].xcom_push(
        key="audit_result",
        value={
            "status": "SUCCESS",
            "ticket_id": policy_result["ticket_id"],
            "approved": policy_result["approved"],
            "approver": policy_result["approver"],
        },
    )


with DAG(
    dag_id="permission_audit_opc",
    start_date=datetime(2024, 1, 1),
    schedule=None,
    catchup=False,
    tags=["calm", "phase2", "opc"],
) as dag:
    task_collect = PythonOperator(task_id="collect_permission_request", python_callable=collect_permission_request)
    task_check = PythonOperator(task_id="check_policy_chain", python_callable=check_policy_chain)
    task_finalize = PythonOperator(task_id="finalize_permission_audit", python_callable=finalize_permission_audit)

    task_collect >> task_check >> task_finalize
