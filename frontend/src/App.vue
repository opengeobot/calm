<script setup>
import { computed, onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";

const { t, locale } = useI18n();
const apiBase = (import.meta.env.VITE_API_BASE || `${window.location.protocol}//${window.location.hostname}:8080`).replace(/\/$/, "");

const health = ref("UNKNOWN");
const role = ref("OPERATOR");
const adminMode = ref(false);
const input = ref("");
const busy = ref(false);
const error = ref("");

const messages = ref([]);
const latestJobCode = ref("");
const latestRepairJobCode = ref("");
const execution = ref({});
const evidence = ref([]);
const evaluation = ref([]);

const pendingApprovals = ref([]);
const approvalTarget = ref("");
const phase4Dashboard = ref({});
const marketItems = ref([]);
const marketInstalls = ref([]);
const marketItem = ref("");
const marketOrg = ref("QA");
const marketVersion = ref("v1.0.0");

const connection = computed(() => (health.value === "UP" ? t("app.connected") : t("app.disconnected")));
const roles = ["OPERATOR", "REVIEWER", "ADMIN"];

const say = (speaker, text, payload = null) => messages.value.push({ id: `${Date.now()}-${Math.random()}`, speaker, text, payload });
const switchLocale = (event) => {
  locale.value = event.target.value;
};

const request = async (path, options = {}) => {
  const response = await fetch(`${apiBase}${path}`, options);
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new Error(payload?.message || `${t("app.error")} (${response.status})`);
  }
  return payload;
};

const fetchExecutionArtifacts = async (jobCode) => {
  evidence.value = await request(`/api/v1/opc/jobs/${jobCode}/evidence`);
  evaluation.value = await request(`/api/v1/opc/jobs/${jobCode}/evaluation`);
};

const runScenario = async (jobModel, runModel, doneMessage) => {
  const created = await request("/api/v1/opc/jobs", {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-Role": role.value },
    body: JSON.stringify(jobModel),
  });
  latestJobCode.value = created.jobCode || "";
  const result = await request(`/api/v1/opc/jobs/${latestJobCode.value}/run`, {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-Role": role.value },
    body: JSON.stringify(runModel),
  });
  execution.value = { jobCode: latestJobCode.value, status: result.status || "DONE", packCode: jobModel.packCode, toolCode: runModel.toolCode };
  await fetchExecutionArtifacts(latestJobCode.value);
  say("assistant", doneMessage, execution.value);
};

const approve = async () => {
  const jobCode = approvalTarget.value || latestJobCode.value;
  if (!jobCode) {
    say("assistant", t("dialog.noJobToApprove"));
    return;
  }
  await request(`/api/v1/opc/jobs/${jobCode}/approve`, {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-Role": "REVIEWER" },
    body: '{"approver":"reviewer","status":"APPROVED","reason":"semantic-review"}',
  });
  say("assistant", t("dialog.approved"), { jobCode });
  await loadApprovals();
};

const runRepair = async (text) => {
  await runScenario(
    { packCode: "data-quality-fix", packVersion: "v1.0.0", riskLevel: "LOW", orgCode: "OPS", inputPayload: JSON.stringify({ intent: text }) },
    { rule: "null_check", dataset: "customer_profile", action: "repair", toolCode: "data_quality_tool", targetColumn: "mobile" },
    t("dialog.runningRepair")
  );
  latestRepairJobCode.value = latestJobCode.value;
};

const runSql = async (text) => {
  const lowered = text.toLowerCase();
  const index = lowered.indexOf("select ");
  const sql = index >= 0 ? text.slice(index).trim() : "SELECT COUNT(*) AS cnt FROM customer_profile";
  await runScenario(
    { packCode: "sql-governance", packVersion: "v1.0.0", riskLevel: "LOW", orgCode: "OPS", inputPayload: JSON.stringify({ intent: text }) },
    { rule: "sql_readonly", dataset: "customer_profile", action: "query", toolCode: "sql_tool", sql, limit: 50 },
    t("dialog.runningSql")
  );
};

const runMetadata = async (text) => {
  await runScenario(
    { packCode: "metadata-ingest", packVersion: "v1.0.0", riskLevel: "LOW", orgCode: "DATA", inputPayload: JSON.stringify({ intent: text }) },
    { rule: "describe", dataset: "customer_profile", action: "describe", toolCode: "metadata_tool" },
    t("dialog.runningMetadata")
  );
};

const runRollback = async () => {
  if (!latestRepairJobCode.value) {
    say("assistant", t("dialog.noJobToRollback"));
    return;
  }
  await runScenario(
    { packCode: "data-quality-fix", packVersion: "v1.0.0", riskLevel: "LOW", orgCode: "OPS", inputPayload: '{"intent":"rollback"}' },
    { rule: "null_check", dataset: "customer_profile", action: "rollback", toolCode: "data_quality_tool", targetColumn: "mobile", rollbackTargetJobCode: latestRepairJobCode.value },
    t("dialog.runningRollback")
  );
};

const routeIntent = async (text) => {
  const normalized = text.toLowerCase();
  if (normalized.includes("approve") || normalized.includes("审批")) return approve();
  if (normalized.includes("rollback") || normalized.includes("回滚")) return runRollback();
  if (normalized.includes("metadata") || normalized.includes("元数据")) return runMetadata(text);
  if (normalized.includes("sql") || normalized.includes("query") || normalized.includes("查询")) return runSql(text);
  if (normalized.includes("repair") || normalized.includes("修复") || normalized.includes("质量")) return runRepair(text);
  say("assistant", t("dialog.unknownIntent"));
};

const send = async () => {
  const text = input.value.trim();
  if (!text) return;
  input.value = "";
  error.value = "";
  busy.value = true;
  say("user", text);
  try {
    await routeIntent(text);
  } catch (ex) {
    error.value = ex?.message || t("app.error");
    say("assistant", error.value);
  } finally {
    busy.value = false;
  }
};

const loadApprovals = async () => {
  const jobs = await request("/api/v1/opc/jobs");
  pendingApprovals.value = jobs.filter((job) => job.status === "PENDING_APPROVAL");
  if (!approvalTarget.value && pendingApprovals.value.length > 0) approvalTarget.value = pendingApprovals.value[0].job_code;
};

const loadPhase4Dashboard = async () => {
  phase4Dashboard.value = await request("/api/v1/phase4/dashboard?days=14");
};
const loadMarketItems = async () => {
  marketItems.value = await request("/api/v1/market/items?limit=50");
  if (!marketItem.value && marketItems.value.length > 0) marketItem.value = marketItems.value[0].item_code;
};
const loadMarketInstalls = async () => {
  marketInstalls.value = await request(`/api/v1/market/installs?orgCode=${encodeURIComponent(marketOrg.value)}&limit=30`);
};
const runMarketAction = async (action) => {
  if (!marketItem.value) throw new Error(t("market.noItemSelected"));
  const body = { itemCode: marketItem.value, orgCode: marketOrg.value };
  if (action === "install") body.version = marketVersion.value;
  const path = action === "install" ? "/api/v1/market/install" : action === "uninstall" ? "/api/v1/market/uninstall" : "/api/v1/market/rollback";
  await request(path, { method: "POST", headers: { "Content-Type": "application/json", "X-Role": "ADMIN" }, body: JSON.stringify(body) });
  say("assistant", t("market.actionDone"), { action, itemCode: marketItem.value, orgCode: marketOrg.value });
  await loadMarketInstalls();
};

onMounted(async () => {
  say("assistant", t("dialog.welcome"));
  say("assistant", t("dialog.intentHint"));
  try {
    health.value = (await request("/api/v1/health")).status || "UNKNOWN";
  } catch {
    health.value = "DOWN";
  }
  await Promise.all([loadApprovals(), loadPhase4Dashboard(), loadMarketItems(), loadMarketInstalls()]);
});
</script>

<template>
  <main class="app">
    <header class="top">
      <div>
        <h1>{{ t("app.title") }}</h1>
        <p>{{ t("app.subtitle") }}</p>
      </div>
      <div class="controls">
        <span>{{ t("app.healthy") }}: {{ connection }}</span>
        <select v-model="role"><option v-for="item in roles" :key="item" :value="item">{{ t(`roles.${item}`) }}</option></select>
        <select :value="locale" @change="switchLocale"><option value="zh-CN">中文</option><option value="en-US">English</option></select>
        <label><input v-model="adminMode" type="checkbox" /> {{ t("app.adminMode") }}</label>
      </div>
    </header>

    <section class="layout">
      <section class="panel">
        <div class="chat">
          <article v-for="item in messages" :key="item.id" class="msg" :class="item.speaker">
            <p>{{ item.text }}</p><pre v-if="item.payload">{{ JSON.stringify(item.payload, null, 2) }}</pre>
          </article>
          <p v-if="busy">{{ t("app.loading") }}</p><p v-if="error" class="error">{{ error }}</p>
        </div>
        <div class="composer"><input v-model="input" :placeholder="t('app.placeholder')" @keydown.enter.prevent="send" /><button type="button" @click="send">{{ t("app.send") }}</button></div>
        <h3>{{ t("cards.execution") }}</h3><pre>{{ JSON.stringify(execution, null, 2) }}</pre>
        <h3>{{ t("cards.evidence") }}</h3><pre>{{ JSON.stringify(evidence.slice(-3), null, 2) }}</pre>
        <h3>{{ t("cards.evaluation") }}</h3><pre>{{ JSON.stringify(evaluation[0] || {}, null, 2) }}</pre>
      </section>

      <aside v-if="adminMode" class="panel">
        <h2>{{ t("review.title") }}</h2>
        <div class="box">
          <button type="button" @click="loadApprovals">{{ t("review.refreshApprovals") }}</button>
          <select v-model="approvalTarget"><option v-for="job in pendingApprovals" :key="job.job_code" :value="job.job_code">{{ job.job_code }} | {{ job.pack_code }} | {{ job.risk_level }}</option></select>
          <button type="button" @click="approve">{{ t("review.approveSelected") }}</button>
        </div>
        <div class="box"><button type="button" @click="loadPhase4Dashboard">{{ t("review.refreshDashboard") }}</button><pre>{{ JSON.stringify(phase4Dashboard, null, 2) }}</pre></div>
        <div class="box">
          <input v-model="marketOrg" /><input v-model="marketVersion" />
          <button type="button" @click="loadMarketItems">{{ t("market.refreshItems") }}</button>
          <button type="button" @click="loadMarketInstalls">{{ t("market.refreshInstalls") }}</button>
          <select v-model="marketItem"><option v-for="item in marketItems" :key="item.item_code" :value="item.item_code">{{ item.item_code }} | {{ item.kind }} | {{ item.current_version }}</option></select>
          <div><button type="button" @click="runMarketAction('install')">{{ t("market.install") }}</button><button type="button" @click="runMarketAction('uninstall')">{{ t("market.uninstall") }}</button><button type="button" @click="runMarketAction('rollback')">{{ t("market.rollback") }}</button></div>
          <pre>{{ JSON.stringify(marketInstalls, null, 2) }}</pre>
        </div>
      </aside>
    </section>
  </main>
</template>

<style scoped>
.app{min-height:100vh;padding:16px;background:#f5f8fb;color:#1f2937;font-family:"Segoe UI",Arial,sans-serif}
.top{display:flex;justify-content:space-between;align-items:center;padding:12px;border:1px solid #d9e1ea;border-radius:10px;background:#fff;margin-bottom:12px}
.top h1{margin:0}.top p{margin:4px 0 0;color:#64748b}.controls{display:flex;gap:8px;align-items:center}
.layout{display:grid;grid-template-columns:1.4fr 1fr;gap:12px}.panel{border:1px solid #d9e1ea;border-radius:10px;background:#fff;padding:12px}
.chat{min-height:280px;max-height:420px;overflow:auto;border:1px solid #e5ebf2;border-radius:8px;padding:8px;background:#f9fbfd}
.msg{margin-bottom:8px;padding:8px;border-radius:8px}.msg.user{background:#e8f1ff}.msg.assistant{background:#edf8ef}
.composer{display:flex;gap:8px;margin-top:8px}.composer input{flex:1}
input,select,button{border:1px solid #cbd5e1;border-radius:8px;padding:8px}button{background:#1f6feb;color:#fff;cursor:pointer}
pre{font-size:12px;background:#101827;color:#e5e7eb;border-radius:8px;padding:8px;overflow:auto}.box{border:1px solid #e5ebf2;border-radius:8px;padding:10px;margin-bottom:10px}
.error{color:#dc2626}@media(max-width:1200px){.layout{grid-template-columns:1fr}}
</style>
