<template>
  <!-- 用例编辑抽屉：底部响应区与「调试」页共用 ApiDebugResponsePane，供用例列表与 AI 草稿复用 -->
  <Drawer
      v-model:open="drawerVisible"
      :size="1100"
      :title="drawerTitle"
      destroy-on-hidden
      :styles="{ body: { padding: '8px 12px 12px', display: 'flex', flexDirection: 'column', overflow: 'hidden', height: '100%' } }"
  >
    <Spin
        class="case-drawer-spin"
        :spinning="caseDebugLoading"
        :description="$t('api.detail.debugging')"
    >
      <div class="case-drawer-content">
        <div class="case-form-region">
          <ApiDebugForm
              ref="caseDebugFormRef"
              v-model="editingCaseData"
              mode="case"
              :disabled="props.disabled"
              @change="caseHasChanges = $event"
              @save="handleCaseSave"
              @send="handleCaseSend"
          />
        </div>
        <ApiDebugResponsePane :debug-result="caseDebugResult" :api-type="editingCaseData?.apiType" />
      </div>
    </Spin>
  </Drawer>
</template>

<script setup lang="ts">
import {computed, ref} from 'vue';
import {useI18n} from 'vue-i18n';
import {App, Drawer, Spin} from 'antdv-next';
import ApiDebugForm from './ApiDebugForm.vue';
import ApiDebugResponsePane from './ApiDebugResponsePane.vue';
import {saveApi, saveCase, debugByConfig} from '@/api/MyApi/apiInterface';
import {saveAiApiCaseDrafts, type ApiCaseDraft} from '@/api/MyApi/aiApiCase';
import {AddApiInterfaceDTO} from '@/types/domain/api/dto/AddApiInterfaceDTO';
import {ApiNodeType} from '@/types/domain/api/apiEnum/ApiNodeType';
import {useProjectStore} from '@/store';
import useTeamStore from '@/store/modules/team';

const props = defineProps<{
  disabled?: boolean;
}>();

const emit = defineEmits<{
  (e: 'saved', payload: {
    mode: 'case' | 'draft';
    draftRef?: any;
    savedId?: number;
    data?: any;
    detail?: any;
  }): void;
}>();

const {t} = useI18n();
const {message} = App.useApp();
const teamStore = useTeamStore();

const drawerVisible = ref(false);
const saveMode = ref<'case' | 'draft'>('case');
const draftRef = ref<ApiCaseDraft | null>(null);
const draftRecordNo = ref('');
const baseQueryNames = ref<string[]>([]);
const baseHeaderNames = ref<string[]>([]);
const editingCaseData = ref<any>(new AddApiInterfaceDTO(ApiNodeType.INTERFACE));
const caseHasChanges = ref(false);
const caseDebugResult = ref<any>(null);
const caseDebugLoading = ref(false);
const caseDebugFormRef = ref();

const drawerTitle = computed(() => t('api.detail.editCase'));

// 打开已存在的正式用例（与原用例列表逻辑一致）
function openCase(caseData: any) {
  saveMode.value = 'case';
  draftRef.value = null;
  draftRecordNo.value = '';
  editingCaseData.value = JSON.parse(JSON.stringify(caseData));
  caseHasChanges.value = false;
  caseDebugResult.value = null;
  drawerVisible.value = true;
}

// 打开 AI 草稿：同一个 ApiDebugForm 抽屉编辑，保存走 PUT /drafts 回写草稿池
function openDraft(caseData: any, draft: ApiCaseDraft, recordNo: string) {
  saveMode.value = 'draft';
  draftRef.value = draft;
  draftRecordNo.value = recordNo;
  editingCaseData.value = JSON.parse(JSON.stringify(caseData));
  baseQueryNames.value = (Array.isArray(caseData?.query) ? caseData.query : [])
      .map((p: any) => p?.name).filter(Boolean);
  baseHeaderNames.value = (Array.isArray(caseData?.requestHeader) ? caseData.requestHeader : [])
      .map((p: any) => p?.name).filter(Boolean);
  caseHasChanges.value = false;
  caseDebugResult.value = null;
  drawerVisible.value = true;
}

function extractParamOverrides(editedList: any[], originalNames: string[]) {
  const list = Array.isArray(editedList) ? editedList : [];
  const edited = list
      .filter((p: any) => p?.name && String(p.name).trim())
      .map((p: any) => ({name: String(p.name).trim(), value: p.value !== undefined && p.value !== null ? String(p.value) : ''}));
  const editedNames = new Set(edited.map((p) => p.name));
  const removed = originalNames.filter((n) => n && !editedNames.has(n));
  return {setList: edited, removeList: removed};
}

async function handleDraftPoolSave(saveData: any) {
  const origin: ApiCaseDraft = draftRef.value || ({} as ApiCaseDraft);
  if (!draftRecordNo.value || !origin.draftId) {
    message.error('草稿会话信息缺失，无法保存');
    return;
  }
  const origOverrides = origin.overrides || {};
  const merged: ApiCaseDraft = {
    ...origin,
    // 扁平 DTO 主字段与兼容字段同步回写
    apiName: saveData.apiName || origin.apiName || origin.caseName || '',
    caseName: saveData.apiName || origin.caseName || origin.apiName || '',
    requestMethod: saveData.requestMethod || origin.requestMethod,
    requestPath: saveData.requestPath || origin.requestPath,
    query: Array.isArray(saveData.query) ? saveData.query : (origin.query || []),
    requestHeader: Array.isArray(saveData.requestHeader) ? saveData.requestHeader : (origin.requestHeader || []),
    cookies: Array.isArray(saveData.cookies) ? saveData.cookies : (origin.cookies || []),
    body: saveData.body || origin.body,
    authConfig: saveData.authConfig || origin.authConfig,
    apiResultAssert: Array.isArray(saveData.apiResultAssert) ? saveData.apiResultAssert : (origin.apiResultAssert || []),
    associationExtraction: Array.isArray(saveData.associationExtraction) ? saveData.associationExtraction : (origin.associationExtraction || []),
  };
  // 兼容早期 overrides 型草稿：仅当原草稿本来就有 overrides 时同步维护
  if (origin.overrides) {
    const q = extractParamOverrides(saveData.query, baseQueryNames.value);
    const h = extractParamOverrides(saveData.requestHeader, baseHeaderNames.value);
    merged.overrides = {
      ...origOverrides,
      setQuery: q.setList.length ? q.setList : undefined,
      removeQueryNames: [...new Set([...(origOverrides.removeQueryNames || []), ...q.removeList])],
      setHeaders: h.setList.length ? h.setList : undefined,
      removeHeaderNames: [...new Set([...(origOverrides.removeHeaderNames || []), ...h.removeList])],
      bodyJson: saveData.body?.json !== undefined ? saveData.body.json : origOverrides.bodyJson,
    };
  }

  try {
    const res: any = await saveAiApiCaseDrafts(draftRecordNo.value, [merged]);
    if (res && (res.data || res.code === 200)) {
      message.success('草稿已保存到草稿池');
      drawerVisible.value = false;
      emit('saved', {mode: 'draft', draftRef: origin, detail: res.data});
    } else {
      message.error(res?.msg || '保存草稿失败');
    }
  } catch (err: any) {
    // 接口报错（如入参和预期状态码完全重复、字段校验错误）时保持抽屉打开让用户继续修改
    if (err && typeof err.code !== 'number') {
      message.error(err?.msg || err?.message || '保存草稿失败');
    }
  }
}

const handleCaseSave = async () => {
  const saveData = caseDebugFormRef.value?.getCurrentData();
  if (!saveData) return;

  if (saveMode.value === 'draft') {
    await handleDraftPoolSave(saveData);
    return;
  }

  saveData.projectId = useProjectStore().getProjectId ?? undefined;
  saveData.teamId = teamStore.getTeamId ?? undefined;

  const res: any = await saveApi(saveData);
  if (res.code === 200) {
    message.success({content: t('api.detail.saveCaseSuccess'), duration: 2});
    drawerVisible.value = false;
    const savedId = typeof res.data === 'number' ? res.data : undefined;
    emit('saved', {mode: 'case', savedId, data: saveData});
  } else {
    message.error({content: res.msg || t('api.detail.saveCaseFailed'), duration: 2});
  }
};

const handleCaseSend = async (data: AddApiInterfaceDTO) => {
  caseDebugLoading.value = true;
  try {
    const res: any = await debugByConfig(data);
    if (res.code === 200 && res.data) {
      caseDebugResult.value = res.data;
      if (res.data.status === 'success') {
        message.success({content: t('api.common.debugSuccess'), duration: 2});
      } else {
        message.error({content: res.data.errorMessage || t('api.common.debugFailed'), duration: 2});
      }
    } else {
      message.error({content: res.msg || res.data?.errorMessage || t('api.common.debugFailed'), duration: 2});
    }
  } catch (e: any) {
    if (e?.data && typeof e.data === 'object' && 'status' in e.data) {
      caseDebugResult.value = e.data;
    }
    message.error({content: e?.msg || e?.data?.errorMessage || t('api.common.debugError'), duration: 2});
  } finally {
    caseDebugLoading.value = false;
  }
};

defineExpose({openCase, openDraft});
</script>

<style scoped>
.case-drawer-spin {
  display: flex;
  flex-direction: column;
  flex: 1;
  height: 100%;
  min-height: 0;
}

.case-drawer-spin :deep(.ant-spin-container) {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  height: 100%;
}

.case-drawer-content {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.case-form-region {
  flex: 1;
  min-height: 140px;
  overflow: hidden;
}
</style>
