import axios from "axios";

const BASE = '/api/scene/locator-heal';

export type LocatorHealScope = 'CURRENT_STEP' | 'LIBRARY';

export function applyLocatorHeal(suggestionId: string, scope: LocatorHealScope, force = false) {
    return axios.post<{ suggestionId: string; scope: string; status: string; idempotent: boolean }>(
        `${BASE}/suggestions/${encodeURIComponent(suggestionId)}/apply`,
        {scope, force},
        {timeout: 180000}
    );
}

export function rollbackLocatorHeal(suggestionId: string) {
    return axios.post<{ suggestionId: string; rolledBack: boolean }>(
        `${BASE}/suggestions/${encodeURIComponent(suggestionId)}/rollback`,
        {},
        {timeout: 60000}
    );
}

export function applyLocatorHealItem(suggestionId: string, itemKey: string) {
    return axios.post<any>(
        `${BASE}/suggestions/${encodeURIComponent(suggestionId)}/apply-item`,
        {itemKey},
        {timeout: 60000}
    );
}

export function dismissLocatorHealItem(suggestionId: string, itemKey: string) {
    return axios.post<any>(
        `${BASE}/suggestions/${encodeURIComponent(suggestionId)}/dismiss-item`,
        {itemKey},
        {timeout: 60000}
    );
}
