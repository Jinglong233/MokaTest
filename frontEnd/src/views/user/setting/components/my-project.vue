<template>
  <Spin :spinning="loading" style="width: 100%">
    <LoadError v-if="loadError" @retry="loadProjects"/>
    <template v-else>
      <Row :gutter="[16, 16]">
        <Col
            v-for="(project, index) in projectList"
            :key="project.id || index"
            :xs="24"
            :md="12"
            :xl="8"
        >
          <Card hoverable class="my-project-card" @click="goProject(project)">
            <div class="project-name">{{ project.projectName }}</div>
            <div class="project-desc">{{ project.description || '暂无描述' }}</div>
            <div class="project-time">{{ formatTime(project.createTime || project.createdAt) }}</div>
          </Card>
        </Col>
      </Row>
      <Empty v-if="!loading && projectList.length === 0" description="暂无项目"/>
    </template>
  </Spin>
</template>

<script lang="ts" setup>
import {onMounted, ref} from "vue";
import {useRouter} from "vue-router";
import {Card, Col, Empty, Row, Spin} from "antdv-next";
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
.my-project-card {
  cursor: pointer;
  height: 100%;
}

.project-name {
  font-weight: 600;
  color: var(--color-text-1);
}

.project-desc {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 40px;
  margin-top: 4px;
  color: var(--color-text-3);
}

.project-time {
  font-size: 12px;
  color: var(--color-text-3);
}
</style>
