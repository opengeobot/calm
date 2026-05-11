export const dialogMessages = {
  "zh-CN": {
    dialog: {
      welcome: "你好，我是 Calm 协作助手。请直接描述目标，我会自动拆分并执行。",
      intentHint: "可尝试：修复数据质量、执行 SQL 查询、提取元数据、回滚最近任务。",
      unknownIntent: "未识别明确意图，请补充目标、数据集和动作。",
      runningRepair: "已触发数据质量修复任务，并开始执行。",
      runningSql: "已创建 SQL 治理任务并执行只读查询。",
      runningMetadata: "已创建元数据任务并执行抽取。",
      runningRollback: "已触发回滚任务，正在恢复目标数据。",
      approved: "已提交审批，任务状态已更新。",
      noJobToApprove: "没有可审批的任务，请先创建高风险任务。",
      noJobToRollback: "没有可回滚的历史任务，请先执行修复任务。",
      noJobToQuery: "当前没有任务上下文，请先触发一次执行。",
    },
  },
  "en-US": {
    dialog: {
      welcome: "Hi, I am Calm assistant. Describe your goal and I will plan and execute.",
      intentHint: "Try: repair data quality, run SQL query, extract metadata, rollback latest job.",
      unknownIntent: "Intent not recognized. Please provide goal, dataset and action.",
      runningRepair: "Data quality repair job has been created and executed.",
      runningSql: "SQL governance job has been created and read-only query executed.",
      runningMetadata: "Metadata job has been created and extraction executed.",
      runningRollback: "Rollback job started to restore target dataset values.",
      approved: "Approval submitted and job status updated.",
      noJobToApprove: "No job available to approve. Create a high-risk job first.",
      noJobToRollback: "No rollback source found. Run a repair job first.",
      noJobToQuery: "No active job context. Trigger one execution first.",
    },
  },
};
