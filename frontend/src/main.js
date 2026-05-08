import { createApp } from "vue";
import { createI18n } from "vue-i18n";
import App from "./App.vue";

const messages = {
  "zh-CN": {
    title: "Calm 控制台",
    subtitle: "数据质量修复 OPC 第一阶段",
    language: "语言",
    refresh: "刷新",
    loading: "加载中...",
    empty: "暂无数据",
    clickHint: "点击左侧菜单加载对应模块数据",
    error: "请求失败",
    unknown: "未知错误",
    pages: {
      workspace: "工作台",
      packs: "能力包",
      opc: "OPC 运行",
      approvals: "审批待办",
      audit: "审计中心",
      eval: "评估中心",
    },
    fields: {
      key: "键",
      value: "值",
      status: "状态",
      version: "版本",
      code: "编码",
      jobCode: "任务编码",
      risk: "风险",
      result: "结果",
      actor: "操作人",
      action: "动作",
      successRate: "成功率",
      duration: "耗时(ms)",
      target: "目标",
      moduleReady: "模块已就绪",
      backend: "后端",
    },
    status: {
      running: "运行中",
      healthy: "服务健康",
    },
  },
  "en-US": {
    title: "Calm Console",
    subtitle: "Data Quality Repair OPC - Phase 1",
    language: "Language",
    refresh: "Refresh",
    loading: "Loading...",
    empty: "No data",
    clickHint: "Click the left menu to load data",
    error: "Request failed",
    unknown: "Unknown error",
    pages: {
      workspace: "Workspace",
      packs: "Capability Packs",
      opc: "OPC 运行",
      approvals: "Approvals",
      audit: "Audit Center",
      eval: "Evaluation Center",
    },
    fields: {
      key: "Key",
      value: "Value",
      status: "Status",
      version: "Version",
      code: "Code",
      jobCode: "Job Code",
      risk: "Risk",
      result: "Result",
      actor: "Actor",
      action: "Action",
      successRate: "Success Rate",
      duration: "Duration(ms)",
      target: "Target",
      moduleReady: "Module Ready",
      backend: "Backend",
    },
    status: {
      running: "Running",
      healthy: "Service Healthy",
    },
  },
};

const i18n = createI18n({
  legacy: false,
  locale: "zh-CN",
  fallbackLocale: "en-US",
  messages,
});

createApp(App).use(i18n).mount("#app");

