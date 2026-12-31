import axios from "axios";
import type {RecordStepDraft} from "./record";

export interface BrowserExploreStartBody {
    goal: string;
    startUrl: string;
    environmentId?: number | null;
    authSceneId?: number | null;
    parentId?: number;
}

export interface BrowserExploreSaveBody {
    name?: string;
    description?: string;
    parentId?: number;
    sceneId?: number;
    syncElementsToLibrary?: boolean;
    elementParentId?: number;
    steps: RecordStepDraft[];
    skipVerify?: boolean;
    sceneSetting?: Record<string, any>;
}

const BASE = (import.meta.env.VITE_API_BASE_URL || '/') + 'api/scene/ai-browser';

export const BROWSER_LIVE_OPEN_EVENT = 'moka:browser-live-open';

export function createBrowserExploreTask(body: BrowserExploreStartBody) {
    return axios.post<{ taskId: string; status: string }>(`${BASE}/tasks`, body);
}

export function getBrowserExploreTask(taskId: string) {
    return axios.get(`${BASE}/tasks/${encodeURIComponent(taskId)}`);
}

export function cancelBrowserExploreTask(taskId: string) {
    return axios.post(`${BASE}/tasks/${encodeURIComponent(taskId)}/cancel`);
}

export function replayBrowserExploreTask(taskId: string, steps: RecordStepDraft[], extra?: { liveToken?: string; stepLocalIds?: number[]; sceneSetting?: Record<string, any> }) {
    return axios.post(`${BASE}/tasks/${encodeURIComponent(taskId)}/replay`, {steps, ...(extra || {})}, {timeout: 120000});
}

export function saveBrowserExploreTask(taskId: string, body: BrowserExploreSaveBody) {
    return axios.post(`${BASE}/tasks/${encodeURIComponent(taskId)}/save`, body, {timeout: 180000});
}

export interface SaveBrowserDraftDirectBody extends BrowserExploreSaveBody {
    steps: RecordStepDraft[];
    batchId?: string;
    environmentId?: number;
    authSceneId?: number;
    storageStatePath?: string;
}

export function saveBrowserDraftDirect(body: SaveBrowserDraftDirectBody) {
    return axios.post(`${BASE}/draft/save`, body, {timeout: 180000});
}

export interface ValidateBrowserDraftBody {
    steps: RecordStepDraft[];
    environmentId?: number;
    authSceneId?: number;
    storageStatePath?: string;
    liveToken?: string;
    stepLocalIds?: number[];
    sceneSetting?: Record<string, any>;
}

export function validateBrowserDraft(body: ValidateBrowserDraftBody) {
    return axios.post(`${BASE}/draft/validate`, body, {timeout: 120000});
}

export function getDraftLiveProgress(token: string) {
    return axios.get(`${BASE}/draft/live-progress`, { params: { token }, timeout: 15000 });
}
