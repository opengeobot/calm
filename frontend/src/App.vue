<script setup>
import { computed, onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";

const { t, locale } = useI18n();
const apiBase = import.meta.env.VITE_API_BASE || "http://localhost:18080";
const serviceStatus = ref("UNKNOWN");
const activePage = ref("workspace");
const loading = ref(false);
const errorMessage = ref("");
const rows = ref([]);

const menuItems = computed(() => [
  { key: "workspace", label: t("pages.workspace"), endpoint: "/api/v1/health" },
  { key: "packs", label: t("pages.packs"), endpoint: "/api/v1/packs" },
  { key: "opc", label: t("pages.opc"), endpoint: "/api/v1/opc/jobs" },
  { key: "approvals", label: t("pages.approvals"), endpoint: "/api/v1/opc/jobs/sample/approvals" },
  { key: "audit", label: t("pages.audit"), endpoint: "/api/v1/audit" },
  { key: "eval", label: t("pages.eval"), endpoint: "/api/v1/opc/jobs/sample/evaluation" },
]);

const pageTitle = computed(() => {
  const item = menuItems.value.find((entry) => entry.key === activePage.value);
  return item ? item.label : "";
});

const switchLocale = (event) => {
  locale.value = event.target.value;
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
  if (page === "eval") {
    return payload.map((item) => ({
      successRate: item.success_rate,
      duration: item.duration_ms,
      result: item.risk_events,
    }));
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
    const response = await fetch(`${apiBase}${item.endpoint}`);
    if (!response.ok) {
      throw new Error(`${t("error")}: ${response.status}`);
    }
    const payload = await response.json();
    rows.value = normalizeRows(key, payload);
  } catch (error) {
    rows.value = [];
    errorMessage.value = error?.message || t("unknown");
  } finally {
    loading.value = false;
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
      {{ t("status.healthy") }}: {{ serviceStatus }} | {{ t("status.running") }}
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
  margin-bottom: 12px;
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

.footer {
  margin-top: 14px;
  color: #4b5563;
  font-size: 13px;
}

@media (max-width: 880px) {
  .content {
    grid-template-columns: 1fr;
  }
}
</style>

