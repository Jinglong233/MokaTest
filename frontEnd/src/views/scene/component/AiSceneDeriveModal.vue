<template>
  <Modal
      :open="visible"
      :title="$t('scene.derive.title')"
      :width="860"
      :mask-closable="false"
      :keyboard="false"
      @cancel="handleCancel"
  >
    <!-- ==================== 表单阶段 ==================== -->
    <template v-if="phase === 'form'">
      <Form layout="vertical" class="derive-form">
        <!-- 源场景只读展示 -->
        <FormItem :label="$t('scene.derive.sourceScene')">
          <div class="derive-source-scene">
            <span class="derive-source-name">{{ sourceScene?.name || '-' }}</span>
            <span v-if="sourceScene?.description" class="derive-source-desc">{{ sourceScene.description }}</span>
          </div>
        </FormItem>

        <!-- 派生指令 -->
        <FormItem :label="$t('scene.derive.instruction')">
          <TextArea
              v-model:value="instruction"
              :placeholder="$t('scene.derive.instructionPlaceholder')"
              :auto-size="{minRows: 3, maxRows: 5}"
              allow-clear
          />
        </FormItem>

        <!-- 发给 AI 的元素范围：目录树多选 -->
        <FormItem :label="$t('scene.derive.elementScope')" required>
          <div class="derive-scope-tree">
            <div style="height: 220px; overflow: auto;">
              <Tree
                  v-if="elementFolderTree.length > 0"
                  :tree-data="elementFolderTree"
                  checkable
                  v-model:checked-keys="folderCheckedKeys"
                  v-model:expanded-keys="folderExpandedKeys"
                  :fieldNames="{key: 'id', title: 'elementName', children: 'children'}"
              >
                <template #switcherIcon>
                  <icon-folder style="font-size: 16px;"/>
                </template>
              </Tree>
              <Empty v-else :description="$t('scene.derive.noElementFolder')"/>
            </div>
          </div>
          <div class="derive-scope-count" :class="{ 'is-over': overLimit }">
            {{ $t('scene.derive.elementCount', { count: selectedElementCount }) }}
          </div>
          <div v-if="overLimit" class="derive-scope-over-tip">
            {{ $t('scene.derive.elementOverLimit', { limit: elementLimit }) }}
          </div>
        </FormItem>

        <!-- 覆盖方向 -->
        <FormItem :label="$t('scene.derive.coverage')">
          <CheckboxGroup v-model:value="coverageDirs">
            <Checkbox :value="coverageValues.NEGATIVE">{{ $t('scene.derive.coverageNegative') }}</Checkbox>
            <Checkbox :value="coverageValues.BOUNDARY">{{ $t('scene.derive.coverageBoundary') }}</Checkbox>
            <Checkbox :value="coverageValues.EXCEPTION">{{ $t('scene.derive.coverageException') }}</Checkbox>
            <Checkbox :value="coverageValues.PERMISSION">{{ $t('scene.derive.coveragePermission') }}</Checkbox>
          </CheckboxGroup>
        </FormItem>

        <!-- 业务规则 / 提示文案 -->
        <FormItem :label="$t('scene.derive.bizRules')">
          <TextArea
              v-model:value="bizRules"
              :placeholder="$t('scene.derive.bizRulesPlaceholder')"
              :maxlength="bizRulesMaxLength"
              show-word-limit
              :auto-size="{minRows: 3, maxRows: 6}"
          />
        </FormItem>

        <!-- 使用说明折叠区 -->
        <Collapse :bordered="false" class="derive-help">
          <CollapsePanel :header="$t('scene.derive.help')" key="help">
            <div class="derive-help-content">{{ $t('scene.derive.helpContent') }}</div>
          </CollapsePanel>
        </Collapse>
      </Form>
    </template>

    <!-- ==================== 生成中 ==================== -->
    <template v-else-if="phase === 'generating'">
      <div class="derive-generating">
        <Space>
          <icon-loading spin/>
          <span>{{ $t('scene.derive.generating') }}</span>
        </Space>
        <div ref="deltaScrollRef" class="derive-delta-log">
          <pre>{{ deltaText }}</pre>
        </div>
        <Alert v-if="warnings.length > 0" type="warning" style="margin-top: 8px;">
          <template #message>
            <div v-for="(w, i) in warnings" :key="i">{{ w }}</div>
          </template>
        </Alert>
      </div>
    </template>

    <!-- ==================== 结果预览 ==================== -->
    <template v-else>
      <Form layout="vertical" class="derive-form">
        <Alert v-if="warnings.length > 0" type="warning" style="margin-bottom: 12px;">
          <template #message>
            <div v-for="(w, i) in warnings" :key="i">{{ w }}</div>
          </template>
        </Alert>
        <Row :gutter="16">
          <Col :span="12">
            <FormItem :label="$t('scene.derive.sceneName')" required>
              <Input v-model:value="draft.name" :maxlength="50" show-count/>
            </FormItem>
          </Col>
          <Col :span="12">
            <FormItem :label="$t('scene.derive.sceneDesc')">
              <Input v-model:value="draft.description" :maxlength="200"/>
            </FormItem>
          </Col>
        </Row>
        <RecordStepList v-model:steps="draft.steps"/>
      </Form>
    </template>

    <!-- ==================== 底部按钮 ==================== -->
    <template #footer>
      <template v-if="phase === 'form'">
        <Button @click="handleCancel">{{ $t('qa.common.cancel') }}</Button>
        <Button type="primary" :disabled="!canGenerate" @click="startGenerate">
          {{ $t('scene.derive.generate') }}
        </Button>
      </template>
      <template v-else-if="phase === 'generating'">
        <Button danger @click="stopGenerate">{{ $t('scene.derive.stop') }}</Button>
      </template>
      <template v-else>
        <Button @click="phase = 'form'">{{ $t('scene.derive.back') }}</Button>
        <Button type="primary" :loading="saving" :disabled="!draft.name?.trim() || draft.steps.length === 0"
                @click="handleSave">
          {{ $t('scene.derive.save') }}
        </Button>
      </template>
    </template>
  </Modal>
</template>

<script lang="ts" setup>
import {computed, h, nextTick, ref, watch} from 'vue';
import {useI18n} from 'vue-i18n';
import {Alert, App, Button, Checkbox, CheckboxGroup, Col, Collapse, CollapsePanel, Empty, Form, FormItem, Input, Modal, Row, Space, TextArea, Tree} from 'antdv-next';
import {IconFolder, IconLoading} from '@/ui/icons';
import RecordStepList from '@/views/scene/component/RecordStepList.vue';
import {getFolderList as getElementFolderList, getAllElementByProjectId} from '@/api/MyApi/element';
import {
  DERIVE_BIZ_RULES_MAX_LENGTH,
  DERIVE_COVERAGE,
  DERIVE_ELEMENT_LIMIT,
  deriveSceneStream,
  saveDerivedScene,
} from '@/api/MyApi/aiSceneDerive';
import type {RecordStepDraft} from '@/api/MyApi/record';
import {Scene} from '@/types/domain/Scene';
import {useProjectStore} from '@/store';

const props = defineProps<{
  visible: boolean;
  /** 源场景（只读展示 + 派生来源） */
  sourceScene: Scene | null;
  /** 源场景所属目录名：用于默认勾选元素库同名目录 */
  sourceFolderName?: string;
}>();

const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'saved'): void;
}>();

const {t} = useI18n();
const { message, modal } = App.useApp();
const projectStore = useProjectStore();

const elementLimit = DERIVE_ELEMENT_LIMIT;
const bizRulesMaxLength = DERIVE_BIZ_RULES_MAX_LENGTH;
const coverageValues = DERIVE_COVERAGE;

// 阶段：form=填写参数，generating=SSE 生成中，result=草稿预览
const phase = ref<'form' | 'generating' | 'result'>('form');

// 表单字段
const instruction = ref('');
const folderCheckedKeys = ref<(number | string)[]>([]);
const folderExpandedKeys = ref<(number | string)[]>([]);
const coverageDirs = ref<string[]>([]);
const bizRules = ref('');

// 元素库数据
const elementFolderTree = ref<any[]>([]);
const elementList = ref<any[]>([]);

// 生成过程
const deltaText = ref('');
const warnings = ref<string[]>([]);
const deltaScrollRef = ref<HTMLElement | null>(null);
let abortController: AbortController | null = null;

// 结果草稿
const draft = ref<{ name: string; description?: string; steps: RecordStepDraft[] }>({name: '', description: '', steps: []});
const saving = ref(false);

// 扁平化目录列表（含 parentId），用于计算每个目录的后代集合
const flatFolders = computed<any[]>(() => {
  const result: any[] = [];
  const walk = (nodes: any[], parentId: number) => {
    (nodes || []).forEach((n) => {
      result.push({id: Number(n.id), parentId, elementName: n.elementName});
      if (n.children?.length) walk(n.children, Number(n.id));
    });
  };
  walk(elementFolderTree.value, 0);
  return result;
});

// 每个目录 id → 自身 + 后代目录 id 集合
const folderScopeMap = computed(() => {
  const childrenMap = new Map<number, number[]>();
  flatFolders.value.forEach((f) => {
    if (!childrenMap.has(f.parentId)) childrenMap.set(f.parentId, []);
    childrenMap.get(f.parentId)!.push(f.id);
  });
  const map = new Map<number, Set<number>>();
  const collect = (id: number, acc: Set<number>) => {
    if (acc.has(id)) return;
    acc.add(id);
    (childrenMap.get(id) || []).forEach((c) => collect(c, acc));
  };
  flatFolders.value.forEach((f) => {
    const scope = new Set<number>();
    collect(f.id, scope);
    map.set(f.id, scope);
  });
  return map;
});

// 已选元素总数：勾选目录（含后代目录）下的元素去重计数
const selectedElementCount = computed(() => {
  const scope = new Set<number>();
  folderCheckedKeys.value.forEach((key) => {
    const s = folderScopeMap.value.get(Number(key));
    if (s) s.forEach((id) => scope.add(id));
  });
  return elementList.value.filter((el) => el.parentId != null && scope.has(Number(el.parentId))).length;
});

const overLimit = computed(() => selectedElementCount.value > elementLimit);

// 提交给后端的目录 id：虚拟根目录（id=0）展开为全部真实目录
const submitFolderIds = computed<number[]>(() => {
  const ids = new Set<number>();
  folderCheckedKeys.value.forEach((key) => {
    const id = Number(key);
    if (id > 0) {
      ids.add(id);
    } else {
      flatFolders.value.forEach((f) => {
        if (f.id > 0) ids.add(f.id);
      });
    }
  });
  return [...ids];
});

const canGenerate = computed(() =>
    submitFolderIds.value.length > 0 && !overLimit.value && phase.value === 'form');

// 打开弹窗：重置并加载元素库目录/元素，默认勾选与源场景同名的元素目录
watch(() => props.visible, async (visible) => {
  if (!visible) return;
  phase.value = 'form';
  instruction.value = '';
  coverageDirs.value = [];
  bizRules.value = '';
  deltaText.value = '';
  warnings.value = [];
  draft.value = {name: '', description: '', steps: []};
  folderCheckedKeys.value = [];

  const projectId = String(projectStore.getProjectId ?? '');
  const [folderRes, elementRes] = await Promise.all([
    getElementFolderList(projectId),
    getAllElementByProjectId(projectId),
  ]);
  elementFolderTree.value = folderRes.data || [];
  elementList.value = elementRes.data || [];
  folderExpandedKeys.value = flatFolders.value.map((f) => f.id);

  if (props.sourceFolderName) {
    const matched = flatFolders.value.find((f) => f.elementName === props.sourceFolderName);
    if (matched) folderCheckedKeys.value = [matched.id];
  }
});

// 生成文本滚动到底部
watch(deltaText, async () => {
  await nextTick();
  if (deltaScrollRef.value) {
    deltaScrollRef.value.scrollTop = deltaScrollRef.value.scrollHeight;
  }
});

// AI 返回的步骤 JSON → 预览草稿步骤
const toDraftStep = (s: any): RecordStepDraft => ({
  stepType: s?.stepType || s?.stepDetail?.stepType || '',
  stepName: s?.stepName || s?.stepDetail?.stepName || '',
  stepDetail: s?.stepDetail ?? s,
});

const startGenerate = () => {
  if (!canGenerate.value) {
    if (folderCheckedKeys.value.length === 0) {
      message.warning(t('scene.derive.selectFolderFirst'));
    }
    return;
  }
  phase.value = 'generating';
  deltaText.value = '';
  warnings.value = [];
  abortController = new AbortController();
  deriveSceneStream({
    sceneId: props.sourceScene!.id!,
    instruction: instruction.value?.trim() || undefined,
    folderIds: submitFolderIds.value,
    coverageDirs: coverageDirs.value,
    bizRules: bizRules.value?.trim() || undefined,
  }, {
    onDelta: (chunk) => {
      deltaText.value += chunk;
    },
    onWarning: (msg) => {
      warnings.value.push(msg);
    },
    onResult: (data) => {
      const steps = (data.steps || []).map(toDraftStep);
      if (steps.length === 0) {
        message.error(t('scene.derive.resultEmpty'));
        phase.value = 'form';
        return;
      }
      draft.value = {
        name: data.name || `${props.sourceScene?.name || ''}-AI`,
        description: data.description || '',
        steps,
      };
      phase.value = 'result';
    },
    onError: (msg) => {
      message.error(msg || t('scene.derive.generateFailed'));
      phase.value = 'form';
    },
  }, abortController.signal);
};

const stopGenerate = () => {
  abortController?.abort();
  abortController = null;
  phase.value = 'form';
};

const handleCancel = () => {
  if (phase.value === 'generating') {
    stopGenerate();
  }
  emit('update:visible', false);
};

const handleSave = async () => {
  if (!props.sourceScene?.id) return;
  saving.value = true;
  try {
    // 最终契约：{deriveFrom, name, description?, steps:[{stepType, stepName, stepDetail}]}
    // 分组目录/项目归属由后端处理；stepDetail 中元素用 elementId 引用，后端自行解析快照
    const steps = draft.value.steps.map((s) => ({
      stepType: s.stepType,
      stepName: s.stepName,
      stepDetail: s.stepDetail,
    }));
    // axios 拦截器对 code !== 200 已统一报错并 reject，resolve 即成功
    const result = await saveDerivedScene({
      deriveFrom: Number(props.sourceScene.id),
      name: draft.value.name.trim(),
      description: draft.value.description || undefined,
      steps,
    });
    const data = result.data;
    if (data && data.sceneId != null) {
      message.success({content: t('scene.derive.saveSuccess'), duration: 1.5});
      // 部分步骤被跳过或后端有告警时，给用户明确提示
      const saveWarnings: string[] = data.warnings || [];
      if ((data.skippedSteps ?? 0) > 0 || saveWarnings.length > 0) {
        modal.warning({
          title: t('scene.derive.saveSkippedTitle'),
          content: () => [
            (data.skippedSteps ?? 0) > 0
                ? h('div', t('scene.derive.saveSkippedContent', {saved: data.savedSteps ?? 0, skipped: data.skippedSteps}))
                : null,
            ...saveWarnings.map((w) => h('div', w)),
          ],
        });
      }
      emit('update:visible', false);
      emit('saved');
    } else {
      message.error({content: t('scene.derive.saveFailed'), duration: 2});
    }
  } catch {
    // 拦截器已弹出错误提示，这里不再重复
  } finally {
    saving.value = false;
  }
};
</script>

<style scoped>
.derive-form :deep(.ant-form-item) {
  margin-bottom: 14px;
}

.derive-source-scene {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 8px 12px;
  background: #f7f8fa;
  border-radius: 4px;
  width: 100%;
}

.derive-source-name {
  font-weight: 600;
  color: #1d2129;
}

.derive-source-desc {
  font-size: 12px;
  color: #86909c;
}

.derive-scope-tree {
  border: 1px solid #e5e6eb;
  border-radius: 4px;
  padding: 8px;
  width: 100%;
}

.derive-scope-count {
  margin-top: 6px;
  font-size: 13px;
  color: #1677ff;
  font-weight: 600;
}

.derive-scope-count.is-over {
  color: #f53f3f;
}

.derive-scope-over-tip {
  font-size: 12px;
  color: #f53f3f;
}

.derive-help {
  margin-top: -4px;
}

.derive-help-content {
  font-size: 13px;
  color: #4e5969;
  line-height: 1.8;
  white-space: pre-wrap;
}

.derive-generating {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.derive-delta-log {
  height: 320px;
  overflow-y: auto;
  border: 1px solid #e5e6eb;
  border-radius: 4px;
  padding: 12px;
  background: #f7f8fa;
}

.derive-delta-log pre {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 13px;
  color: #4e5969;
}
</style>
