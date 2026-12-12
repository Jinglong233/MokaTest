<template>
  <div class="mock-config-panel">
    <Row :gutter="16" style="margin-bottom: 16px">
      <Col :span="6">
        <Space>
          <span>{{ $t('api.mockConfig.enabled') }}</span>
          <Switch
            :checked="localMockResponse.enabled"
            :disabled="disabled"
            @change="(val: boolean) => { localMockResponse.enabled = val; onDataChange(); }"
          />
        </Space>
      </Col>
      <Col :span="6">
        <Space>
          <span>{{ $t('api.mockConfig.statusCode') }}</span>
          <InputNumber
            :value="localMockResponse.statusCode"
            :min="100"
            :max="999"
            :disabled="disabled"
            @change="(val: number | null) => { localMockResponse.statusCode = val as number; onDataChange(); }"
          />
        </Space>
      </Col>
      <Col :span="6">
        <Space>
          <span>{{ $t('api.mockConfig.delay') }}</span>
          <InputNumber
            :value="localMockResponse.delayMs"
            :min="0"
            :max="60000"
            :disabled="disabled"
            @change="(val: number | null) => { localMockResponse.delayMs = val as number; onDataChange(); }"
          />
        </Space>
      </Col>
    </Row>

    <Row :gutter="16" class="mock-content-row">
      <Col :span="14" class="mock-left">
        <Tabs v-model:active-key="activeTab" class="mock-inner-tabs">
          <TabPane key="header" :tab="$t('api.mockConfig.responseHeader')">
            <ParameterTable
              ref="headerTableRef"
              context="mockHeader"
              :disabled="disabled"
              @change="onDataChange"
            />
          </TabPane>
          <TabPane key="body" :tab="$t('api.mockConfig.responseBody')">
            <div class="mock-body-follow">
              <Alert v-if="hasResponseSchema" type="info" :message="$t('api.mockConfig.schemaFollowTip')" />
              <Alert v-else type="warning" :message="$t('api.mockConfig.noSchemaTip')" />
            </div>
          </TabPane>
        </Tabs>
      </Col>

      <Col :span="10" class="mock-right">
        <Card :title="$t('api.mockConfig.preview')" size="small" class="preview-card">
          <template #extra>
            <Button
              type="primary"
              size="small"
              :loading="previewLoading"
              @click="loadPreview"
            >{{ $t('api.mockConfig.regenerate') }}
            </Button>
          </template>
          <pre class="preview-code">{{
              previewResult || $t('api.mockConfig.previewPlaceholder')
            }}</pre>
        </Card>
      </Col>
    </Row>
  </div>
</template>

<script setup lang="ts">
  import {
    computed,
    nextTick,
    onMounted,
    ref,
    watch,
  } from 'vue';
  import { Alert, App, Button, Card, Col, InputNumber, Row, Space, Switch, TabPane, Tabs } from 'antdv-next';
  import { useI18n } from 'vue-i18n';
  import ParameterTable from './ParameterTable.vue';
  import { MockResponse } from '@/types/domain/api/requestModel/MockResponse';
  import { ResponseSchema } from '@/types/domain/api/requestModel/ResponseSchema';
  import { previewResponseSchema } from '@/api/MyApi/mock';

  const { t } = useI18n();
  const { message } = App.useApp();

  const props = defineProps<{
    modelValue?: MockResponse;
    /** 接口的响应定义（Mock 响应体跟随其生成） */
    responseSchema?: ResponseSchema;
    disabled?: boolean;
  }>();

  const emit = defineEmits<{
    (e: 'update:modelValue', value: MockResponse): void;
    (e: 'change'): void;
  }>();

  const localMockResponse = ref<MockResponse>(new MockResponse());
  const headerTableRef = ref();
  const previewLoading = ref(false);
  const previewResult = ref('');
  const activeTab = ref('header');

  const hasResponseSchema = computed(() => {
    const rs = props.responseSchema;
    return !!rs && rs.mode && rs.mode !== 'NONE';
  });

  watch(
    () => props.modelValue,
    (newVal) => {
      if (newVal) {
        const cloned = JSON.parse(JSON.stringify(newVal));
        if (!cloned.statusCode) {
          cloned.statusCode = 200;
        }
        localMockResponse.value = cloned;
        nextTick(() => {
          headerTableRef.value?.setData(localMockResponse.value.headers || []);
        });
      }
    },
    { immediate: true }
  );

  const onDataChange = () => {
    if (headerTableRef.value) {
      localMockResponse.value.headers = headerTableRef.value.getData();
    }
    emit(
      'update:modelValue',
      JSON.parse(JSON.stringify(localMockResponse.value))
    );
    emit('change');
  };

  const loadPreview = async () => {
    if (!hasResponseSchema.value || !props.responseSchema) {
      previewResult.value = '';
      return;
    }
    previewLoading.value = true;
    try {
      const { data } = await previewResponseSchema(props.responseSchema);
      try {
        const parsed = JSON.parse(data);
        previewResult.value = JSON.stringify(parsed, null, 2);
      } catch (e) {
        previewResult.value = data;
      }
    } catch (e) {
      previewResult.value = '';
      message.error(t('api.mockConfig.previewFailed'));
    } finally {
      previewLoading.value = false;
    }
  };

  // 响应定义变化时自动刷新预览
  watch(() => props.responseSchema, loadPreview, { deep: true });

  onMounted(() => {
    loadPreview();
  });

  defineExpose({
    getData: () => {
      return {
        ...JSON.parse(JSON.stringify(localMockResponse.value)),
        headers: headerTableRef.value?.getData() || [],
      };
    },
  });
</script>

<style scoped>
  .mock-config-panel {
    height: 100%;
    display: flex;
    flex-direction: column;
  }

  .mock-content-row {
    flex: 1;
    min-height: 0;
  }

  .mock-left,
  .mock-right {
    height: 100%;
  }

  .mock-inner-tabs {
    height: 100%;
    display: flex;
    flex-direction: column;
  }

  .mock-inner-tabs :deep(.ant-tabs-content-holder),
  .mock-inner-tabs :deep(.ant-tabs-body-holder) {
    flex: 1;
    min-height: 0;
  }

  .mock-inner-tabs :deep(.ant-tabs-content),
  .mock-inner-tabs :deep(.ant-tabs-body) {
    height: 100%;
    padding: 0;
  }

  .mock-inner-tabs :deep(.ant-tabs-tabpane) {
    height: 100%;
    padding: 0;
  }

  .mock-body-follow {
    padding: 4px 0;
  }

  .preview-card {
    height: 100%;
    display: flex;
    flex-direction: column;
  }

  .preview-card :deep(.ant-card-body) {
    flex: 1;
    min-height: 0;
  }

  .preview-code {
    height: 100%;
    overflow: auto;
    background: #f5f5f5;
    padding: 12px;
    border-radius: 4px;
    font-family: monospace;
    white-space: pre-wrap;
    word-break: break-all;
    margin: 0;
  }
</style>
