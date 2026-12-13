<template>
  <div class="ai-mcp-page">
    <Breadcrumb :items="['menu.ai', 'menu.qa.aiMcp']" />
    <Alert type="info" style="margin-bottom: 16px">
      {{ $t('qa.ai.mcp.tip') }}
    </Alert>
    <Card :title="$t('qa.ai.mcp.title')" variant="borderless">
      <template #extra>
        <Button @click="loadTools"><icon-refresh /> {{ $t('qa.ai.mcp.refresh') }}</Button>
      </template>
      <Table :data-source="tools" :loading="loading" :pagination="false" size="small" row-key="name" :columns="columns">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'params'">
            <div v-for="p in record.parameters" :key="p.name" style="margin-bottom: 4px">
              <Tag color="blue">{{ p.name }}</Tag>
              <span style="color: var(--color-text-3); margin-left: 6px; font-size: 12px">{{ p.type }}</span>
              <span style="margin-left: 6px; font-size: 12px">{{ p.description }}</span>
            </div>
          </template>
        </template>
        <template #emptyText><Empty :description="$t('qa.ai.mcp.empty')" /></template>
      </Table>
    </Card>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useI18n } from 'vue-i18n';
import { Alert, Button, Card, Empty, Table, Tag } from 'antdv-next';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import axios from 'axios';

const { t } = useI18n();

const tools = ref<any[]>([]);
const loading = ref(false);

const columns = computed(() => [
  { title: t('qa.ai.mcp.colName'), dataIndex: 'name', key: 'name', width: 200 },
  { title: t('qa.ai.mcp.colDesc'), dataIndex: 'description', key: 'description', width: 200 },
  { title: t('qa.ai.mcp.colParams'), key: 'params' },
]);

async function loadTools() {
  loading.value = true;
  try {
    const res: any = await axios.get('/api/mcp/tools');
    if (res.code === 200) tools.value = res.data || [];
  } catch {} finally { loading.value = false; }
}

onMounted(loadTools);
</script>

<style scoped>
.ai-mcp-page { padding: 12px 20px 16px; }
</style>
