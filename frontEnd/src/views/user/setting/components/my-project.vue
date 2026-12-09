<template>
  <n-spin :show="loading" style="width: 100%">
    <LoadError v-if="loadError" @retry="loadProjects"/>
    <template v-else>
      <n-grid cols="2 xl:3" responsive="screen" :x-gap="16" :y-gap="16">
        <n-grid-item
            v-for="(project, index) in projectList"
            :key="project.id || index"
            class="my-project-item"
        >
          <n-card hoverable @click="goProject(project)">
            <n-space vertical :size="4">
              <n-text strong>{{ project.projectName }}</n-text>
              <n-text :depth="3" class="project-desc">
                {{ project.description || '暂无描述' }}
              </n-text>
              <n-text :depth="3" style="font-size: 12px">
                {{ formatTime(project.createTime || project.createdAt) }}
              </n-text>
            </n-space>
          </n-card>
        </n-grid-item>
      </n-grid>
      <n-empty v-if="!loading && projectList.length === 0" description="暂无项目"/>
    </template>
  </n-spin>
</template>

<script lang="ts" setup>
import {onMounted, ref} from "vue";
import {useRouter} from "vue-router";
import {allProject} from "@/api/MyApi/project";
import useLoadState from "@/hooks/useLoadState";
import LoadError from "@/components/load-error/index.vue";
import {useProjectStore} from "@/store";

const router = useRouter();
const projectStore = useProjectStore();
const {loading, loadError, track} = useLoadState();
const projectList = ref<any[]>([]);

const formatTime = (t?: string) => {
  if (!t) return '';
  // 后端返回 'yyyy-MM-dd HH:mm:ss' 或 ISO，统一只展示日期部分
  return String(t).replace('T', ' ').slice(0, 10);
};

const goProject = (project: any) => {
  if (!project?.id) return;
  projectStore.setProject(project.id, project.projectName || '');
  router.push({name: 'ProjectInfo'});
};

const loadProjects = async () => {
  const res: any = await track(allProject());
  projectList.value = res?.data || [];
};

onMounted(loadProjects);
</script>

<style scoped lang="less">
.my-project-item {
  :deep(.n-card) {
    cursor: pointer;
    height: 100%;
  }
}

.project-desc {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 40px;
}
</style>
