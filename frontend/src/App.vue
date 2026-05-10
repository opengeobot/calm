<script setup>
import { computed, onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";

const { t, locale } = useI18n();
const resolveApiBase = () => {
  const configured = import.meta.env.VITE_API_BASE;
  if (configured && String(configured).trim()) {
    return String(configured).trim().replace(/\/$/, "");
  }
  const protocol = window.location.protocol;
  const host = window.location.hostname || "localhost";
  // In docker full profile, frontend commonly runs on 15173 while backend maps to 58080.
  if (window.location.port === "15173") {
    return `${protocol}//${host}:58080`;
  }
  return `${protocol}//${host}:8080`;
};
const apiBase = resolveApiBase();
const serviceStatus = ref("UNKNOWN");
const activePage = ref("workspace");
const loading = ref(false);
const errorMessage = ref("");
const rows = ref([]);
const operationMessage = ref("");
const selectedJobCode = ref("");
const selectedRole = ref("OPERATOR");
const createRiskLevel = ref("LOW");
const jobInput = ref('{"alert":"null_columns"}');
const createPackCode = ref("data-quality-fix");
const createPackVersion = ref("v1.0.0");
const runDataset = ref("customer_profile");
const runRule = ref("null_check");
const runAction = ref("repair");
const runToolCode = ref("data_quality_tool");
const runSql = ref('SELECT customer_id, name, mobile, age FROM customer_profile');
const runLimit = ref(50);
const runTargetColumn = ref("mobile");
const runRollbackTargetJobCode = ref("");
const dashboardDays = ref(14);
const phase3DashboardDays = ref(28);
const phase2ActionCode = ref("");
const phase2ActionTitle = ref("");
const phase2OwnerRole = ref("OPC_OWNER");
const phase2ActionStatus = ref("TODO");
const phase3ActionCode = ref("");
const phase3ActionTitle = ref("");
const phase3OwnerRole = ref("PLATFORM_ENGINEER");
const phase3ActionStatus = ref("TODO");

const menuItems = computed(() => [
  { key: "workspace", label: t("pages.workspace"), endpoint: "/api/v1/health" },
  { key: "packs", label: t("pages.packs"), endpoint: "/api/v1/packs" },
  { key: "opc", label: t("pages.opc"), endpoint: "/api/v1/opc/jobs" },
  { key: "approvals", label: t("pages.approvals"), endpoint: "/api/v1/opc/jobs" },
  { key: "audit", label: t("pages.audit"), endpoint: "/api/v1/audit" },
  { key: "eval", label: t("pages.eval"), endpoint: "/api/v1/opc/jobs" },
  { key: "tools", label: t("pages.tools"), endpoint: "/api/v1/tools" },
  { key: "memory", label: t("pages.memory"), endpoint: "/api/v1/memory/search?keyword=quality&limit=5" },
  { key: "distill", label: t("pages.distill"), endpoint: "/api/v1/distillation/suggestions" },
  { key: "phase2", label: t("pages.phase2"), endpoint: "/api/v1/phase2/dashboard?days=14" },
  { key: "phase3", label: t("pages.phase3"), endpoint: "/api/v1/phase3/dashboard?days=28" },
  { key: "readiness", label: t("pages.readiness"), endpoint: "/api/v1/stages/readiness" },
]);

const pageTitle = computed(() => {
  const item = menuItems.value.find((entry) => entry.key === activePage.value);
  return item ? item.label : "";
});

const switchLocale = (event) => {
  locale.value = event.target.value;
};

const setMessage = (message) => {
  operationMessage.value = message;
};

const loadBackendHealth = async () => {
  try {
    const response = await fetch(`${apiBase}/api/v1/health`);
    if (!response.ok) {
      serviceStatus.value = "DOWN";
      return;
    }
    const data = await response.json();
    serviceStatus.value = data.status || "UNKNOWN";
  } catch (error) {
    serviceStatus.value = "DOWN";
  }
};

const normalizeRows = (page, payload) => {
  if (page === "workspace") {
    return [
      { key: t("fields.backend"), value: payload.status || "UNKNOWN", status: t("fields.moduleReady") },
      { key: "time", value: payload.time || "-", status: "OK" },
    ];
  }
  if (page === "readiness") {
    return [payload];
  }
  if (!Array.isArray(payload)) {
    return [];
  }
  if (page === "packs") {
    return payload.map((item) => ({
      code: item.pack_code,
      version: item.version,
      status: item.status,
    }));
  }
  if (page === "opc") {
    return payload.map((item) => ({
      jobCode: item.job_code,
      pack: `${item.pack_code}:${item.pack_version}`,
      status: item.status,
      risk: item.risk_level,
    }));
  }
  if (page === "approvals") {
    return payload
      .filter((item) => item.status === "PENDING_APPROVAL")
      .map((item) => ({
        jobCode: item.job_code,
        status: item.status,
        risk: item.risk_level,
      }));
  }
  if (page === "eval") {
    return payload.map((item) => ({
      jobCode: item.job_code,
      status: item.status,
      risk: item.risk_level,
    }));
  }
  if (page === "audit") {
    return payload.map((item) => ({
      actor: item.actor,
      action: item.action,
      target: item.target,
      result: item.result,
    }));
  }
  if (page === "distill") {
    return payload.map((item) => ({
      id: item.id,
      pack: `${item.pack_code}:${item.base_version}`,
      suggestedVersion: item.suggested_version,
      status: item.status,
    }));
  }
  if (page === "phase2") {
    if (Array.isArray(payload)) {
      return payload.map((item) => ({
        actionCode: item.action_code,
        title: item.title,
        priority: item.priority,
        ownerRole: item.owner_role,
        status: item.status,
        dueDate: item.due_date,
      }));
    }
    return [payload];
  }
  if (page === "phase3") {
    if (Array.isArray(payload)) {
      return payload.map((item) => ({
        actionCode: item.action_code,
        title: item.title,
        priority: item.priority,
        ownerRole: item.owner_role,
        status: item.status,
        dueDate: item.due_date,
      }));
    }
    return [payload];
  }
  return payload;
};

const fetchJson = async (path, options = {}) => {
  const response = await fetch(`${apiBase}${path}`, options);
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const message = payload?.message || `${t("error")}: ${response.status}`;
    throw new Error(message);
  }
  return payload;
};

const loadPage = async (key) => {
  activePage.value = key;
  loading.value = true;
  errorMessage.value = "";
  rows.value = [];
  const item = menuItems.value.find((entry) => entry.key === key);
  if (!item) {
    loading.value = false;
    return;
  }
  try {
    const payload = await fetchJson(item.endpoint);
    rows.value = normalizeRows(key, payload);
  } catch (error) {
    rows.value = [];
    errorMessage.value = error?.message || t("unknown");
  } finally {
    loading.value = false;
  }
};

const createJob = async () => {
  try {
    const payload = await fetchJson("/api/v1/opc/jobs", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Role": selectedRole.value,
      },
      body: JSON.stringify({
        packCode: createPackCode.value,
        packVersion: createPackVersion.value,
        riskLevel: createRiskLevel.value,
        inputPayload: jobInput.value,
      }),
    });
    selectedJobCode.value = payload.jobCode || "";
    setMessage(`${t("createJob")}: ${payload.jobCode} (${payload.status})`);
    await loadPage("opc");
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const approveJob = async () => {
  if (!selectedJobCode.value) {
    setMessage("jobCode is required");
    return;
  }
  try {
    const payload = await fetchJson(`/api/v1/opc/jobs/${selectedJobCode.value}/approve`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Role": "REVIEWER",
      },
      body: JSON.stringify({
        approver: "reviewer",
        status: "APPROVED",
        reason: "manual approval",
      }),
    });
    setMessage(`${t("approveJob")}: ${payload.status}`);
    await loadPage("approvals");
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const runJob = async () => {
  if (!selectedJobCode.value) {
    setMessage("jobCode is required");
    return;
  }
  try {
    const payload = await fetchJson(`/api/v1/opc/jobs/${selectedJobCode.value}/run`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Role": selectedRole.value,
      },
      body: JSON.stringify({
        rule: runRule.value,
        dataset: runDataset.value,
        action: runAction.value,
        toolCode: runToolCode.value,
        sql: runSql.value,
        limit: runLimit.value,
        targetColumn: runTargetColumn.value,
        rollbackTargetJobCode: runRollbackTargetJobCode.value,
        memoryKeyword: runDataset.value,
      }),
    });
    setMessage(`${t("runJob")}: ${payload.status || "DONE"}`);
    await loadPage("opc");
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const loadEvidence = async () => {
  if (!selectedJobCode.value) {
    setMessage("jobCode is required");
    return;
  }
  try {
    const payload = await fetchJson(`/api/v1/opc/jobs/${selectedJobCode.value}/evidence`);
    rows.value = payload;
    activePage.value = "opc";
    setMessage(`${t("loadEvidence")}: ${payload.length}`);
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const loadEvaluation = async () => {
  if (!selectedJobCode.value) {
    setMessage("jobCode is required");
    return;
  }
  try {
    const payload = await fetchJson(`/api/v1/opc/jobs/${selectedJobCode.value}/evaluation`);
    rows.value = payload;
    activePage.value = "eval";
    setMessage(`${t("loadEvaluation")}: ${payload.length}`);
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const loadSuggestions = async () => {
  try {
    await loadPage("distill");
    setMessage(t("loadSuggestions"));
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const loadPhase2Dashboard = async () => {
  try {
    const payload = await fetchJson(`/api/v1/phase2/dashboard?days=${dashboardDays.value}`);
    rows.value = normalizeRows("phase2", payload);
    activePage.value = "phase2";
    setMessage(`phase2 dashboard loaded(${dashboardDays.value}d)`);
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const loadPhase3Dashboard = async () => {
  try {
    const payload = await fetchJson(`/api/v1/phase3/dashboard?days=${phase3DashboardDays.value}`);
    rows.value = normalizeRows("phase3", payload);
    activePage.value = "phase3";
    setMessage(`phase3 dashboard loaded(${phase3DashboardDays.value}d)`);
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const loadPhase2Actions = async () => {
  try {
    const payload = await fetchJson("/api/v1/phase2/actions");
    rows.value = normalizeRows("phase2", payload);
    activePage.value = "phase2";
    setMessage(`phase2 actions loaded: ${payload.length}`);
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const loadPhase3Actions = async () => {
  try {
    const payload = await fetchJson("/api/v1/phase3/actions");
    rows.value = normalizeRows("phase3", payload);
    activePage.value = "phase3";
    setMessage(`phase3 actions loaded: ${payload.length}`);
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const createPhase2Action = async () => {
  if (!phase2ActionCode.value || !phase2ActionTitle.value) {
    setMessage("actionCode/title is required");
    return;
  }
  try {
    await fetchJson("/api/v1/phase2/actions", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Role": "REVIEWER",
      },
      body: JSON.stringify({
        actionCode: phase2ActionCode.value,
        title: phase2ActionTitle.value,
        ownerRole: phase2OwnerRole.value,
        status: phase2ActionStatus.value,
        actionType: "运营",
        priority: "P1",
        acceptanceCriteria: "满足第二阶段指标阈值",
      }),
    });
    setMessage(`phase2 action created: ${phase2ActionCode.value}`);
    await loadPhase2Actions();
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const createPhase3Action = async () => {
  if (!phase3ActionCode.value || !phase3ActionTitle.value) {
    setMessage("phase3 actionCode/title is required");
    return;
  }
  try {
    await fetchJson("/api/v1/phase3/actions", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Role": "REVIEWER",
      },
      body: JSON.stringify({
        actionCode: phase3ActionCode.value,
        title: phase3ActionTitle.value,
        ownerRole: phase3OwnerRole.value,
        status: phase3ActionStatus.value,
        actionType: "企业级运营",
        priority: "P1",
        acceptanceCriteria: "满足第三阶段核心指标阈值",
      }),
    });
    setMessage(`phase3 action created: ${phase3ActionCode.value}`);
    await loadPhase3Actions();
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const markPhase2ActionDone = async () => {
  if (!phase2ActionCode.value) {
    setMessage("actionCode is required");
    return;
  }
  try {
    const payload = await fetchJson(`/api/v1/phase2/actions/${phase2ActionCode.value}/status`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Role": "REVIEWER",
      },
      body: JSON.stringify({
        status: "DONE",
        notes: "completed in console",
      }),
    });
    setMessage(`phase2 action updated: ${payload.status}`);
    await loadPhase2Actions();
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const markPhase3ActionDone = async () => {
  if (!phase3ActionCode.value) {
    setMessage("phase3 actionCode is required");
    return;
  }
  try {
    const payload = await fetchJson(`/api/v1/phase3/actions/${phase3ActionCode.value}/status`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Role": "REVIEWER",
      },
      body: JSON.stringify({
        status: "DONE",
        notes: "completed in console",
      }),
    });
    setMessage(`phase3 action updated: ${payload.status}`);
    await loadPhase3Actions();
  } catch (error) {
    setMessage(error?.message || t("unknown"));
  }
};

const refreshCurrent = () => {
  loadPage(activePage.value);
};

onMounted(async () => {
  await loadBackendHealth();
  await loadPage("workspace");
});
</script>

<template>
  <main class="app-shell">
    <header class="app-header">
      <div class="brand">
        <img src="/logo.png" alt="Calm logo" class="logo" />
        <div>
          <h1>{{ t("title") }}</h1>
          <p>{{ t("subtitle") }}</p>
        </div>
      </div>
      <div class="header-actions">
        <button class="refresh-btn" type="button" @click="refreshCurrent">{{ t("refresh") }}</button>
        <label class="lang-select">
          {{ t("language") }}
          <select :value="locale" @change="switchLocale">
            <option value="zh-CN">中文</option>
            <option value="en-US">English</option>
          </select>
        </label>
      </div>
    </header>

    <section class="content">
      <aside class="sidebar">
        <button
          v-for="item in menuItems"
          :key="item.key"
          type="button"
          class="menu-btn"
          :class="{ active: activePage === item.key }"
          @click="loadPage(item.key)"
        >
          {{ item.label }}
        </button>
      </aside>

      <section class="panel">
        <h2>{{ pageTitle }}</h2>
        <p class="hint">{{ t("clickHint") }}</p>
        <p class="hint">{{ t("opsHint") }}</p>

        <div class="ops-grid">
          <label>
            jobCode
            <input v-model="selectedJobCode" type="text" />
          </label>
          <label>
            packCode
            <select v-model="createPackCode">
              <option value="data-quality-fix">data-quality-fix</option>
              <option value="sql-governance">sql-governance</option>
              <option value="metadata-ingest">metadata-ingest</option>
            </select>
          </label>
          <label>
            packVersion
            <input v-model="createPackVersion" type="text" />
          </label>
          <label>
            {{ t("role") }}
            <select v-model="selectedRole">
              <option value="OPERATOR">OPERATOR</option>
              <option value="ADMIN">ADMIN</option>
              <option value="REVIEWER">REVIEWER</option>
            </select>
          </label>
          <label>
            riskLevel
            <select v-model="createRiskLevel">
              <option value="LOW">LOW</option>
              <option value="HIGH">HIGH</option>
            </select>
          </label>
          <label>
            toolCode
            <select v-model="runToolCode">
              <option value="data_quality_tool">data_quality_tool</option>
              <option value="sql_tool">sql_tool</option>
              <option value="metadata_tool">metadata_tool</option>
            </select>
          </label>
          <label>
            dataset
            <input v-model="runDataset" type="text" />
          </label>
          <label>
            rule
            <input v-model="runRule" type="text" />
          </label>
          <label>
            action
            <input v-model="runAction" type="text" />
          </label>
          <label>
            targetColumn
            <input v-model="runTargetColumn" type="text" />
          </label>
          <label>
            sql
            <input v-model="runSql" type="text" />
          </label>
          <label>
            limit
            <input v-model="runLimit" type="number" min="1" max="500" />
          </label>
          <label>
            rollbackTargetJobCode
            <input v-model="runRollbackTargetJobCode" type="text" />
          </label>
          <label>
            phase2Days
            <input v-model="dashboardDays" type="number" min="1" max="90" />
          </label>
          <label>
            phase3Days
            <input v-model="phase3DashboardDays" type="number" min="1" max="180" />
          </label>
        </div>
        <label class="input-block">
          inputPayload(json-string)
          <input v-model="jobInput" type="text" />
        </label>
        <div class="action-row">
          <button class="refresh-btn" type="button" @click="createJob">{{ t("createJob") }}</button>
          <button class="refresh-btn" type="button" @click="approveJob">{{ t("approveJob") }}</button>
          <button class="refresh-btn" type="button" @click="runJob">{{ t("runJob") }}</button>
          <button class="refresh-btn" type="button" @click="loadEvidence">{{ t("loadEvidence") }}</button>
          <button class="refresh-btn" type="button" @click="loadEvaluation">{{ t("loadEvaluation") }}</button>
          <button class="refresh-btn" type="button" @click="loadSuggestions">{{ t("loadSuggestions") }}</button>
          <button class="refresh-btn" type="button" @click="loadPhase2Dashboard">{{ t("loadPhase2Dashboard") }}</button>
          <button class="refresh-btn" type="button" @click="loadPhase2Actions">{{ t("loadPhase2Actions") }}</button>
          <button class="refresh-btn" type="button" @click="loadPhase3Dashboard">{{ t("loadPhase3Dashboard") }}</button>
          <button class="refresh-btn" type="button" @click="loadPhase3Actions">{{ t("loadPhase3Actions") }}</button>
        </div>
        <div class="ops-grid">
          <label>
            actionCode
            <input v-model="phase2ActionCode" type="text" />
          </label>
          <label>
            actionTitle
            <input v-model="phase2ActionTitle" type="text" />
          </label>
          <label>
            ownerRole
            <input v-model="phase2OwnerRole" type="text" />
          </label>
          <label>
            actionStatus
            <select v-model="phase2ActionStatus">
              <option value="TODO">TODO</option>
              <option value="DOING">DOING</option>
              <option value="DONE">DONE</option>
              <option value="BLOCKED">BLOCKED</option>
            </select>
          </label>
        </div>
        <div class="action-row">
          <button class="refresh-btn" type="button" @click="createPhase2Action">{{ t("createPhase2Action") }}</button>
          <button class="refresh-btn" type="button" @click="markPhase2ActionDone">{{ t("markPhase2ActionDone") }}</button>
        </div>
        <div class="ops-grid">
          <label>
            phase3ActionCode
            <input v-model="phase3ActionCode" type="text" />
          </label>
          <label>
            phase3ActionTitle
            <input v-model="phase3ActionTitle" type="text" />
          </label>
          <label>
            phase3OwnerRole
            <input v-model="phase3OwnerRole" type="text" />
          </label>
          <label>
            phase3ActionStatus
            <select v-model="phase3ActionStatus">
              <option value="TODO">TODO</option>
              <option value="DOING">DOING</option>
              <option value="DONE">DONE</option>
              <option value="BLOCKED">BLOCKED</option>
            </select>
          </label>
        </div>
        <div class="action-row">
          <button class="refresh-btn" type="button" @click="createPhase3Action">{{ t("createPhase3Action") }}</button>
          <button class="refresh-btn" type="button" @click="markPhase3ActionDone">{{ t("markPhase3ActionDone") }}</button>
        </div>
        <p v-if="operationMessage" class="state">{{ t("message") }}: {{ operationMessage }}</p>

        <p v-if="loading" class="state">{{ t("loading") }}</p>
        <p v-else-if="errorMessage" class="state error">{{ errorMessage }}</p>
        <p v-else-if="rows.length === 0" class="state">{{ t("empty") }}</p>

        <div v-else class="table-wrap">
          <table>
            <thead>
              <tr>
                <th v-for="(value, key) in rows[0]" :key="`head-${key}`">{{ key }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(row, index) in rows" :key="`row-${index}`">
                <td v-for="(value, key) in row" :key="`cell-${index}-${key}`">{{ value }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </section>

    <footer class="footer">
      {{ t("status.healthy") }}: {{ serviceStatus }} | {{ t("status.running") }} | API: {{ apiBase }}
    </footer>
  </main>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  background: linear-gradient(180deg, #f0f7f5 0%, #ffffff 55%);
  color: #1f2937;
  font-family: "Segoe UI", Arial, sans-serif;
  padding: 18px;
  box-sizing: border-box;
}

.app-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: rgba(255, 255, 255, 0.9);
  border: 1px solid #dbece6;
  border-radius: 16px;
  padding: 14px 18px;
  box-shadow: 0 6px 22px rgba(41, 83, 68, 0.08);
}

.brand {
  display: flex;
  align-items: center;
  gap: 14px;
}

.logo {
  width: 58px;
  height: 58px;
  border-radius: 12px;
  object-fit: cover;
  border: 1px solid #dbece6;
}

h1 {
  margin: 0 0 4px 0;
  font-size: 24px;
}

p {
  margin: 0;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.refresh-btn {
  border: 1px solid #83b7a8;
  background: #ffffff;
  color: #2c5d4c;
  border-radius: 8px;
  padding: 8px 12px;
  cursor: pointer;
}

.lang-select select {
  margin-left: 8px;
  border: 1px solid #c9dfd6;
  border-radius: 8px;
  padding: 5px 8px;
}

.content {
  display: grid;
  grid-template-columns: 220px 1fr;
  gap: 14px;
  margin-top: 14px;
}

.sidebar {
  background: #ffffff;
  border: 1px solid #dbece6;
  border-radius: 14px;
  padding: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.menu-btn {
  text-align: left;
  border: 1px solid transparent;
  background: #f6fbf9;
  color: #274f42;
  border-radius: 10px;
  padding: 10px;
  cursor: pointer;
  transition: all 0.15s ease-in-out;
}

.menu-btn:hover {
  border-color: #8ab8aa;
  background: #edf8f4;
}

.menu-btn.active {
  background: #2f6f5a;
  color: #ffffff;
}

.panel {
  background: #ffffff;
  border: 1px solid #dbece6;
  border-radius: 14px;
  padding: 16px;
  min-height: 320px;
}

h2 {
  margin: 0 0 6px 0;
}

.hint {
  color: #6b7280;
  margin-bottom: 8px;
}

.state {
  color: #4b5563;
}

.state.error {
  color: #b42318;
}

.table-wrap {
  overflow: auto;
  border: 1px solid #e4efeb;
  border-radius: 10px;
}

table {
  width: 100%;
  border-collapse: collapse;
}

th,
td {
  padding: 9px 10px;
  border-bottom: 1px solid #edf3f0;
  text-align: left;
  font-size: 13px;
}

th {
  background: #f6fbf9;
  color: #3b4d46;
}

.ops-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 8px;
}

.ops-grid label,
.input-block {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: #4b5563;
}

input,
select {
  border: 1px solid #c9dfd6;
  border-radius: 8px;
  padding: 6px 8px;
}

.input-block {
  margin-bottom: 8px;
}

.action-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 10px;
}

.footer {
  margin-top: 14px;
  color: #4b5563;
  font-size: 13px;
}

@media (max-width: 880px) {
  .content {
    grid-template-columns: 1fr;
  }
  .ops-grid {
    grid-template-columns: 1fr;
  }
}
</style>
