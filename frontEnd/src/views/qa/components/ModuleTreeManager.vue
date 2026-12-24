<template>
  <div class="module-tree-manager">
    <div v-if="showSearch" class="module-list-search-wrap">
      <InputSearch
        v-model:value="searchKey"
        placeholder="输入模块名称筛选"
        class="module-list-search"
      />
      <slot name="search-extra" />
    </div>
    <div v-if="showActions" class="module-list-actions">
      <Popover
        :content="isExpandAll ? '展开全部' : '折叠全部'"
        placement="top"
        style="flex: 1"
      >
        <Button style="width: 100%" @click="handleTreeExpand">
          <template #icon>
            <IconMenuFold v-if="isExpandAll" />
            <IconMenuUnfold v-if="!isExpandAll" />
          </template>
        </Button>
      </Popover>
      <Popover content="新建根模块" placement="top" style="flex: 1">
        <Button
          v-permission="'qa:module:create'"
          style="width: 100%"
          @click="handleAddSub({ id: 0, moduleName: '' })"
        >
          <template #icon>
            <IconPlus />
          </template>
        </Button>
      </Popover>
    </div>
    <div class="module-list-scrollbar">
      <Skeleton v-if="loading" active :title="false" :paragraph="{ rows: 10 }" class="tree-skeleton" />
      <Tree
        v-show="!loading"
        ref="moduleTreeRef"
        :tree-data="displayTreeData"
        :field-names="{ key: 'id', title: 'moduleName', children: 'children' }"
        :draggable="!searchKey"
        block-node
        :selected-keys="selectedKeys"
        v-model:expanded-keys="expandedKeys"
        @select="onTreeSelect"
        @drop="handleTreeDrop"
        @dragstart="isDragging = true"
        @dragend="isDragging = false"
      >
        <template #switcherIcon="nodeData">
          <IconApps
            v-if="nodeData.data?.id === 0"
            style="font-size: 16px; color: #86909c"
          />
          <IconFolder v-else style="font-size: 16px; color: #86909c" />
        </template>
        <template #titleRender="nodeData">
          <div class="tree-node-title">
            <Tooltip
              :title="nodeData.moduleName"
              placement="top"
              :open="isDragging ? false : undefined"
            >
              <div class="tree-node-main">
                <!-- 叶子节点没有展开槽，图标用绝对定位放进缩进槽，与可展开节点的文件夹图标对齐 -->
                <IconApps
                  v-if="nodeData.id === 0 && !nodeData.children?.length"
                  class="tree-node-leaf-icon"
                  style="color: #86909c"
                />
                <IconFolder
                  v-else-if="nodeData.id !== 0 && !nodeData.children?.length"
                  class="tree-node-leaf-icon"
                  style="color: #86909c"
                />
                <span class="tree-node-name">{{ nodeData.moduleName }}</span>
                <span class="tree-node-count">{{ nodeData.totalCaseCount ?? nodeData.caseCount ?? 0 }}</span>
              </div>
            </Tooltip>
            <span class="node-extra-actions">
              <Dropdown :trigger="['hover']" placement="bottom" :menu="nodeMenu(nodeData)">
                <Button type="text" size="small" class="node-extra-btn" @click.stop>
                  <template #icon>
                    <IconMore class="node-extra-icon" />
                  </template>
                </Button>
              </Dropdown>
            </span>
          </div>
        </template>
      </Tree>
    </div>

    <!-- 新增/编辑弹窗 -->
    <Modal
      v-model:open="modalVisible"
      :title="modalTitle"
      :width="480"
      :mask-closable="false"
      @ok="handleSave"
      @cancel="modalVisible = false"
    >
      <Form :model="formData" layout="vertical">
        <FormItem label="模块名称" required>
          <Input v-model:value="formData.moduleName" placeholder="请输入模块名称" />
        </FormItem>
        <FormItem label="父模块">
          <TreeSelect
            v-model:value="formData.parentId"
            :tree-data="parentModuleTreeData"
            :field-names="{ label: 'moduleName', value: 'id', children: 'children' }"
            placeholder="不选则为根模块"
            allow-clear
          />
        </FormItem>
      </Form>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, watch, computed, nextTick } from 'vue';
import {
  App,
  Button,
  Dropdown,
  Form,
  FormItem,
  Input,
  InputSearch,
  Modal,
  Popover,
  Skeleton,
  Tooltip,
  Tree,
} from 'antdv-next';
import TreeSelect from '@/components/common/SafeTreeSelect.vue';
import {
  IconFolder,
  IconApps,
  IconMenuFold,
  IconMenuUnfold,
  IconMore,
  IconPlus,
} from '@/ui/icons';
import { usePermissionStore, useProjectStore } from '@/store';
import {
  getQaModuleList,
  saveQaModule,
  deleteQaModule,
  sortQaModule,
} from '@/api/MyApi/qa';

interface Props {
  showSearch?: boolean;
  showActions?: boolean;
  showVirtualRoot?: boolean;
  selectedKeys?: (string | number)[];
  defaultExpandAll?: boolean;
  moduleType?: string;
  rootName?: string;
}

const props = withDefaults(defineProps<Props>(), {
  showSearch: true,
  showActions: false,
  showVirtualRoot: false,
  selectedKeys: () => [],
  defaultExpandAll: false,
  moduleType: 'CASE',
  rootName: '',
});

const emit = defineEmits<{
  (e: 'select', selectedKeys: any[], nodeData?: any): void;
  (e: 'changed', type: 'add' | 'update' | 'delete' | 'sort', payload?: any): void;
}>();

const { message, modal } = App.useApp();
const projectStore = useProjectStore();
const permissionStore = usePermissionStore();

const loading = ref(false);
const moduleList = ref<any[]>([]);

const modalVisible = ref(false);
const modalTitle = ref('');
const formData = ref<any>({});
const isEdit = ref(false);
const currentEditId = ref<number | null>(null);

const searchKey = ref('');
const moduleTreeRef = ref();
const isExpandAll = ref(props.defaultExpandAll);
const expandedKeys = ref<any[]>([]);
const isDragging = ref(false);

// 加载模块列表
const loadData = async () => {
  if (!projectStore.getProjectId) return;
  loading.value = true;
  try {
    const res: any = await getQaModuleList(projectStore.getProjectId, props.moduleType);
    moduleList.value = res.data || [];
    backendTotalCount.value = typeof res.totalCount === 'number' ? res.totalCount : null;
  } catch (e) {
    console.error(e);
  } finally {
    loading.value = false;
  }
};

// 构建树形数据（同时聚合子模块用例数，便于展示 [xx]）
const buildTree = (list: any[], parentId = 0): any[] => {
  return list
    .filter((item) => item.parentId === parentId)
    .sort((a, b) => (a.sort || 0) - (b.sort || 0))
    .map((item) => {
      const children = buildTree(list, item.id);
      const childrenCount = children.reduce(
        (sum, child) => sum + (child.totalCaseCount || 0),
        0
      );
      return {
        ...item,
        children,
        totalCaseCount: (item.caseCount || 0) + childrenCount,
      };
    });
};

const moduleTreeData = computed(() => {
  return buildTree(moduleList.value);
});

// 虚拟根节点包装；总数优先用后端全量口径（含未选模块的记录），无则退化为各模块之和
const backendTotalCount = ref<number | null>(null);
const treeWithVirtualRoot = computed(() => {
  if (!props.showVirtualRoot) return moduleTreeData.value;
  const totalCount = backendTotalCount.value ?? moduleTreeData.value.reduce(
    (sum, node) => sum + (node.totalCaseCount || 0),
    0
  );
  return [
    {
      id: 0,
      moduleName: props.rootName || (props.moduleType === 'REVIEW' ? '全部评审' : '全部用例'),
      parentId: -1,
      totalCaseCount: totalCount,
      children: moduleTreeData.value,
    },
  ];
});

// 搜索过滤
const searchData = (keyword: string, data: any[]) => {
  const loop = (list: any[]): any[] => {
    const result: any[] = [];
    list.forEach((item: any) => {
      if (item.moduleName.indexOf(keyword) > -1) {
        result.push({ ...item });
      } else if (item.children) {
        const filterData = loop(item.children);
        if (filterData.length) {
          result.push({
            ...item,
            children: filterData,
          });
        }
      }
    });
    return result;
  };
  return loop(data);
};

const displayTreeData = computed(() => {
  const source = treeWithVirtualRoot.value;
  if (!searchKey.value) return source;
  return searchData(searchKey.value, source);
});

// 父模块选择树：编辑时排除当前模块及其子模块，避免循环引用
const parentModuleTreeData = computed(() => {
  const filterTree = (list: any[]): any[] => {
    return list
      .filter((item) => item.id !== currentEditId.value)
      .map((item) => ({
        ...item,
        children: filterTree(item.children || []),
      }));
  };
  return [
    {
      id: 0,
      moduleName: '根模块',
      children: filterTree(moduleTreeData.value),
    },
  ];
});

const collectKeyTree = (nodes: any[], out: any[] = []): any[] => {
  nodes.forEach((node) => {
    out.push(node.id);
    if (node.children?.length) collectKeyTree(node.children, out);
  });
  return out;
};

// 展开/折叠全部（antd Tree 用受控 expandedKeys 替代 Arco 的 expandAll 实例方法）
const setExpandAll = (state: boolean) => {
  isExpandAll.value = state;
  expandedKeys.value = state ? collectKeyTree(displayTreeData.value) : [];
};

const handleTreeExpand = () => {
  setExpandAll(!isExpandAll.value);
};

// 树数据变化（加载完成 / 搜索过滤）时，若处于展开态则同步展开新节点
watch(displayTreeData, (data) => {
  if (isExpandAll.value) expandedKeys.value = collectKeyTree(data);
});

const handleSelect = (selectedKeys: any[], nodeData: any) => {
  emit('select', selectedKeys, nodeData);
};

const onTreeSelect = (keys: any[], info: any) => {
  handleSelect(keys, info?.node?.dataRef ?? info?.node);
};

const nodeMenu = (nodeData: any) => {
  const items: any[] = [];
  if (permissionStore.hasPermission('qa:module:create')) {
    items.push({
      key: 'add',
      label: nodeData.id === 0 ? '新增根模块' : '新增子模块',
      onClick: ({ domEvent }: any) => {
        domEvent?.stopPropagation();
        handleAddSub(nodeData);
      },
    });
  }
  if (nodeData.id !== 0 && permissionStore.hasPermission('qa:module:update')) {
    items.push({
      key: 'edit',
      label: '编辑',
      onClick: ({ domEvent }: any) => {
        domEvent?.stopPropagation();
        handleEdit(nodeData);
      },
    });
  }
  if (nodeData.id !== 0 && permissionStore.hasPermission('qa:module:delete')) {
    items.push({
      key: 'delete',
      label: '删除',
      onClick: ({ domEvent }: any) => {
        domEvent?.stopPropagation();
        handleDeleteConfirm(nodeData.id);
      },
    });
  }
  return { items };
};

const handleAddSub = (record: any) => {
  isEdit.value = false;
  currentEditId.value = null;
  modalTitle.value =
    record.id === 0 ? '新增根模块' : `新增「${record.moduleName}」的子模块`;
  formData.value = {
    projectId: projectStore.getProjectId,
    parentId: record.id,
    moduleType: props.moduleType,
  };
  modalVisible.value = true;
};

const handleEdit = (record: any) => {
  isEdit.value = true;
  currentEditId.value = record.id;
  modalTitle.value = '编辑模块';
  formData.value = { ...record };
  modalVisible.value = true;
};

const handleSave = async () => {
  // Arco Modal 点确定即关闭；保持同样行为
  modalVisible.value = false;
  if (!formData.value.moduleName || formData.value.moduleName.trim() === '') {
    message.warning('请输入模块名称');
    return;
  }
  try {
    const res: any = await saveQaModule(formData.value);
    if (res.code === 200) {
      message.success('保存成功');
      await loadData();
      emit('changed', isEdit.value ? 'update' : 'add', { ...formData.value });
    }
  } catch (e) {
    console.error(e);
  }
};

const handleDelete = async (id: number) => {
  try {
    const res: any = await deleteQaModule(id);
    if (res.code === 200) {
      message.success('删除成功');
      await loadData();
      emit('changed', 'delete', { id });
    }
  } catch (e) {
    console.error(e);
  }
};

const handleDeleteConfirm = (id: number) => {
  modal.confirm({
    title: '确认删除？',
    content:
      '删除后，模块将不再可见；关联的需求/Bug/用例将失去模块归属，子模块将变为根模块。',
    cancelText: '取消',
    okText: '确认',
    onOk: async () => {
      await handleDelete(id);
    },
  });
};

// 收集当前节点及其所有后代节点的ID
const collectDescendantIds = (node: any): number[] => {
  const ids = [node.id];
  const children = node.children || [];
  children.forEach((child: any) => {
    ids.push(...collectDescendantIds(child));
  });
  return ids;
};

const handleTreeDrop = async (info: any) => {
  const dragNode = info.dragNode?.dataRef ?? info.dragNode;
  const dropNode = info.node?.dataRef ?? info.node;
  const moduleId = Number(dragNode.id);
  const dropNodeId = Number(dropNode.id);

  // antd dropPosition 为节点内索引，换算成 Arco 语义：-1 前、1 后、0 内部
  const dropPos = String(info.node?.pos ?? '0-0').split('-');
  const dropPosition = info.dropPosition - Number(dropPos[dropPos.length - 1]);

  // 计算目标父节点ID
  let targetParentId: number;
  if (dropPosition === 0) {
    // 放到目标节点内部，成为子节点
    targetParentId = dropNodeId;
  } else {
    // 放到目标节点前面或后面，同级
    targetParentId = dropNode.parentId ?? 0;
  }

  // 不能把自己拖到自己里面
  if (moduleId === targetParentId) {
    message.warning('不能将模块移动到自身内部');
    return;
  }

  // 不能把自己拖到后代节点里
  const descendantIds = collectDescendantIds(dragNode);
  if (descendantIds.includes(targetParentId)) {
    message.warning('不能将模块移动到其子模块下');
    return;
  }

  // 计算目标索引
  const getSiblings = (parentId: number): any[] => {
    if (parentId === 0) {
      return moduleTreeData.value;
    }
    const findNode = (nodes: any[]): any =>
      nodes.find((node) => {
        if (node.id === parentId) return true;
        if (node.children?.length) {
          return !!findNode(node.children);
        }
        return false;
      }) || null;
    const parent = findNode(moduleTreeData.value);
    return parent?.children || [];
  };

  const siblings = getSiblings(targetParentId).filter(
    (s: any) => s.id !== moduleId
  );
  let targetIndex: number;
  if (dropPosition === 0) {
    // 放入内部，追加到子节点末尾
    targetIndex = siblings.length;
  } else {
    targetIndex = siblings.findIndex((s: any) => s.id === dropNodeId);
    if (targetIndex === -1) targetIndex = 0;
    if (dropPosition === 1) {
      targetIndex += 1;
    }
  }

  try {
    const res: any = await sortQaModule(
      moduleId,
      targetParentId,
      targetIndex
    );
    if (res.code === 200) {
      message.success('排序已保存');
      await loadData();
      emit('changed', 'sort', { moduleId, targetParentId, targetIndex });
    }
  } catch (e) {
    console.error(e);
  }
};

watch(
  () => searchKey.value,
  (val) => {
    if (val) {
      setExpandAll(true);
    }
  }
);

onMounted(() => {
  loadData().then(() => {
    if (props.defaultExpandAll) {
      setExpandAll(true);
    }
  });
});

watch(
  () => projectStore.getProjectId,
  (newId) => {
    if (newId) loadData();
  },
  { immediate: true }
);

// 暴露展开/折叠方法给父组件
defineExpose({
  loadData,
  expandAll: (state: boolean) => {
    nextTick(() => setExpandAll(state));
  },
});
</script>

<style scoped lang="less">
.module-tree-manager {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.module-list-search-wrap {
  padding: 0 4px;
  margin-bottom: 8px;
  display: flex;
  align-items: center;
  gap: 6px;
}

.module-list-search {
  flex: 1;
  min-width: 0;
}

.module-list-actions {
  display: flex;
  width: 100%;
  padding: 0 4px;
  margin-bottom: 8px;
}

.module-list-scrollbar {
  flex: 1;
  min-height: 0;
  overflow-x: hidden;
  overflow-y: auto;
  padding: 0 4px;
}

.tree-skeleton {
  padding: 16px 4px;
}

:deep(.ant-tree) {
  background: transparent;
  margin-top: 4px;
}

:deep(.ant-tree-treenode) {
  width: 100%;
  padding: 0;
  border-radius: 4px;
}

/* 隐藏拖拽手柄占位；整个节点标题区域可拖动 */
:deep(.ant-tree-draggable-icon) {
  display: none;
}

:deep(.ant-tree-node-content-wrapper) {
  min-width: 0;
  flex: 1;
}

:deep(.ant-tree-title) {
  display: flex;
  flex: 1;
  min-width: 0;
}

.tree-node-title {
  position: relative;
  display: flex;
  align-items: center;
  flex: 1;
  min-width: 0;
  max-width: 100%;
  margin: 1px 0;
  padding-right: 24px;
}

.tree-node-main {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 1;
  min-width: 0;
}

.tree-node-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
  min-width: 0;
}

/* 叶子节点图标：定位到标题左侧的缩进槽内，与展开槽里的文件夹图标同列 */
.tree-node-leaf-icon {
  position: absolute;
  right: calc(100% + 16px);
  top: 50%;
  transform: translateY(-50%);
  font-size: 16px;
  flex-shrink: 0;
}

.tree-node-count {
  flex-shrink: 0;
  font-size: 12px;
  color: #86909c;
  margin-left: 2px;
  font-variant-numeric: tabular-nums;
}

/* 更多操作默认隐藏，悬浮时绝对定位到节点标题右侧 */
.node-extra-actions {
  position: absolute;
  right: 4px;
  top: 50%;
  transform: translateY(-50%);
  visibility: hidden;
  z-index: 1;
}

:deep(.ant-tree-treenode:hover) .node-extra-actions {
  visibility: visible;
}

.node-extra-btn {
  padding: 0 4px;
}

.node-extra-icon {
  color: #2f6bff;
  font-size: 12px;
}
</style>
