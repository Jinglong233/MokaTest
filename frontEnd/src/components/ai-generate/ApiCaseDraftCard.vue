<template>
  <div class="draft-card">
    <Table
        :columns="columns"
        :data-source="drafts"
        :pagination="false"
        size="small"
        :scroll="{ y: 260 }"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'check'">
          <Checkbox v-model:checked="record._checked" :disabled="record._adopted"/>
        </template>
        <template v-else-if="column.key === 'name'">
          <Input v-if="editable && !record._adopted" v-model:value="record.caseName" size="small"/>
          <span v-else>{{ record.caseName }}</span>
          <Tag v-if="record._adopted" color="green" style="margin-left: 4px">{{ $t('components.aiGenerate.adoptedTag') }}</Tag>
        </template>
        <template v-else-if="column.key === 'type'">
          <Tag :color="record.enumFallback ? 'orange' : undefined">{{ record.caseType }}</Tag>
        </template>
        <template v-else-if="column.key === 'priority'">
          <Tag :color="record.enumFallback ? 'orange' : undefined">{{ record.priority }}</Tag>
        </template>
        <template v-else-if="column.key === 'steps'">
          {{ record.testSteps?.length || 0 }}
        </template>
        <template v-else-if="column.key === 'description'">
          {{ record.description || '-' }}
        </template>
        <template v-else-if="column.key === 'assert'">
          {{ record.assertions?.length || 0 }}
        </template>
        <template v-else-if="column.key === 'body'">
          <Tag v-if="record.bodyJson" color="blue">{{ $t('components.aiGenerate.bodyOverride') }}</Tag>
          <span v-else style="color: #86909c">{{ $t('components.aiGenerate.bodyInherit') }}</span>
        </template>
      </template>
    </Table>
    <!-- 采纳操作条：仅最新一轮且未过期可编辑时出现 -->
    <div v-if="editable" class="draft-actions">
      <Button size="small" :disabled="adoptableCount === 0" @click="toggleAll">
        {{ allChecked ? $t('components.aiGenerate.deselectAll') : $t('components.aiGenerate.selectAll') }}
      </Button>
      <Button
          v-if="adoptableCount > 0"
          type="primary"
          size="small"
          :loading="adopting"
          :disabled="checkedCount === 0"
          @click="handleAdopt"
      >
        {{ $t('components.aiGenerate.adoptSelected', { count: checkedCount }) }}
      </Button>
      <Tag v-else color="green">{{ $t('components.aiGenerate.allAdopted') }}</Tag>
    </div>
  </div>
</template>

<script setup lang="ts">
import {computed} from 'vue';
import {useI18n} from 'vue-i18n';
import {Button, Checkbox, Input, Table, Tag} from 'antdv-next';

/**
 * AI 生成草稿表格卡片（scene='case' 与 scene='apiCase' 两套列）
 *
 * 纯展示 + 勾选/行内改名，勾选态直接落在 drafts 元素的 _checked/_adopted 上；
 * 点击入库只 emit 洗净的草稿数据，API 调用与结果回写由父组件完成。
 */
const props = defineProps<{
    scene: 'case' | 'apiCase';
    drafts: any[];
    /** 是否可编辑（最新一轮且会话未过期）：控制勾选列、名称编辑与采纳操作条 */
    editable: boolean;
    adopting?: boolean;
}>();

const emit = defineEmits<{
    (e: 'adopt', items: any[]): void;
}>();

const {t} = useI18n();

const columns = computed(() => {
    const cols: any[] = [];
    if (props.editable) {
        cols.push({title: '', key: 'check', width: 40});
    }
    cols.push({title: t('components.aiGenerate.colName'), key: 'name', width: 200});
    if (props.scene === 'case') {
        cols.push(
            {title: t('components.aiGenerate.colType'), key: 'type', width: 90},
            {title: t('components.aiGenerate.colPriority'), key: 'priority', width: 70},
            {title: t('components.aiGenerate.colSteps'), key: 'steps', width: 70},
        );
    } else {
        cols.push(
            {title: t('components.aiGenerate.colDescription'), key: 'description', width: 200},
            {title: t('components.aiGenerate.colAssert'), key: 'assert', width: 60},
            {title: 'Body', key: 'body', width: 70},
        );
    }
    return cols;
});

const checkedCount = computed(() =>
    props.drafts.filter((d: any) => d._checked && !d._adopted).length);

const adoptableCount = computed(() =>
    props.drafts.filter((d: any) => !d._adopted).length);

const allChecked = computed(() =>
    adoptableCount.value > 0 && checkedCount.value === adoptableCount.value);

function toggleAll() {
    const target = !allChecked.value;
    props.drafts.forEach((d: any) => { if (!d._adopted) d._checked = target; });
}

function handleAdopt() {
    const items = props.drafts
        .filter((d: any) => d._checked && !d._adopted)
        .map(({_checked, _adopted, ...rest}: any) => rest);
    emit('adopt', items);
}
</script>

<style scoped>
.draft-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 8px;
  align-items: center;
}
</style>
