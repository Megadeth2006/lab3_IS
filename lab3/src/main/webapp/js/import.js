async function uploadImportFile() {
    const out = document.getElementById('importResultAlert');
    out.classList.add('d-none');

    const auth = getAuth();
    if (!auth || !auth.token) {
        showToast('Сначала войдите в систему', 'danger');
        return;
    }

    const fileInput = document.getElementById('importFileInput');
    if (!fileInput.files || fileInput.files.length === 0) {
        out.className = 'alert alert-warning mt-3 mb-0';
        out.textContent = 'Выберите JSON-файл для загрузки';
        out.classList.remove('d-none');
        return;
    }

    const formData = new FormData();
    formData.append('file', fileInput.files[0]);

    const failBetweenEl = document.getElementById('failBetweenCheck');
    const qs = (failBetweenEl && failBetweenEl.checked) ? '?failBetween=true' : '';

    try {
        const res = await fetch(BASE_PATH + '/import-file' + qs, {
            method: 'POST',
            headers: {
                'Authorization': 'Bearer ' + auth.token
            },
            body: formData
        });

        const data = await res.json();
        if (!res.ok) {
            throw new Error(data.error || `Ошибка импорта HTTP ${res.status}`);
        }

        out.className = 'alert alert-success mt-3 mb-0';
        out.textContent = `Импорт #${data.id} (2PC) успешен! Добавлено Worker: ${data.addedCount}. Файл сохранён в MinIO: ${data.fileName || ''}`;
        out.classList.remove('d-none');
        fileInput.value = '';
        showToast(`Импортировано объектов: ${data.addedCount}`);

        await loadImportHistory();
        await loadAllAux();
        await loadWorkers();
        loadCacheStats();
    } catch (e) {
        out.className = 'alert alert-danger mt-3 mb-0';
        out.textContent = `2PC откат выполнен (ни БД, ни MinIO не изменены): ${e.message}`;
        out.classList.remove('d-none');
        showToast('Импорт отклонён (2PC ABORT)', 'danger');
        await loadImportHistory();
    }
}

async function loadImportHistory() {
    try {
        const list = await apiFetch('/import-history');
        const tbody = document.getElementById('importHistoryBody');
        if (!list || list.length === 0) {
            tbody.innerHTML = '<tr><td colspan="7" class="text-center text-muted py-3">История импорта пуста</td></tr>';
            return;
        }
        tbody.innerHTML = list.map(h => {
            const badge = h.status === 'SUCCESS'
                ? '<span class="badge bg-success">SUCCESS</span>'
                : (h.status === 'FAILED' ? '<span class="badge bg-danger">FAILED</span>' : '<span class="badge bg-warning text-dark">IN_PROGRESS</span>');
            const countText = h.status === 'SUCCESS' && h.addedCount !== null ? h.addedCount : '—';
            const fileCell = h.hasFile
                ? `<button class="btn btn-sm btn-outline-success py-0 px-2" onclick="downloadImportFile(${h.id}, '${escapeHtml(h.fileName || ('import-' + h.id + '.json'))}')">Скачать (${escapeHtml(h.fileName || 'file.json')})</button>`
                : '<span class="text-muted">—</span>';
            return `
                <tr>
                    <td>${h.id}</td>
                    <td>${badge}</td>
                    <td>${escapeHtml(h.username)}</td>
                    <td class="fw-semibold">${countText}</td>
                    <td>${fileCell}</td>
                    <td class="small text-danger">${h.errorMessage ? escapeHtml(h.errorMessage) : '<span class="text-muted">—</span>'}</td>
                    <td class="small">${formatDate(h.createdAt)}</td>
                </tr>
            `;
        }).join('');
    } catch (e) {
        showToast(e.message, 'danger');
    }
}

async function downloadImportFile(id, fileName) {
    const auth = getAuth();
    if (!auth || !auth.token) return;
    try {
        const res = await fetch(`${API}/import-history/${id}/file`, {
            headers: { 'Authorization': 'Bearer ' + auth.token }
        });
        if (!res.ok) {
            const err = await res.json().catch(() => ({ error: `HTTP ${res.status}` }));
            throw new Error(err.error || 'Не удалось скачать файл');
        }
        const blob = await res.blob();
        const a = document.createElement('a');
        a.href = URL.createObjectURL(blob);
        a.download = fileName;
        a.click();
        URL.revokeObjectURL(a.href);
    } catch (e) {
        showToast(e.message, 'danger');
    }
}

// --- L2 JPA Cache (Infinispan + CDI Interceptor) ---
async function loadCacheStats() {
    try {
        const s = await apiFetch('/admin/cache-stats');
        const el = document.getElementById('cacheStatsText');
        if (el) {
            el.innerHTML = `Hits: <strong>${s.hits}</strong> | Misses: <strong>${s.misses}</strong> | Puts: <strong>${s.puts}</strong> | Hit ratio: <strong>${s.hitRatio}%</strong>`;
        }
        const sw = document.getElementById('cacheLogSwitch');
        if (sw) sw.checked = !!s.loggingEnabled;
    } catch (e) {
        console.error(e);
    }
}

async function toggleCacheLogging() {
    const enabled = document.getElementById('cacheLogSwitch').checked;
    try {
        await apiFetch(`/admin/cache-stats?enabled=${enabled}`, { method: 'POST' });
        showToast(enabled ? 'Логирование L2 Cache ВКЛЮЧЕНО' : 'Логирование L2 Cache ВЫКЛЮЧЕНО', 'info');
        loadCacheStats();
    } catch (e) {
        showToast(e.message, 'danger');
        loadCacheStats();
    }
}

async function resetCacheStats() {
    try {
        await apiFetch('/admin/cache-stats/reset', { method: 'POST' });
        showToast('Счётчики статистики L2 Cache сброшены', 'info');
        loadCacheStats();
    } catch (e) {
        showToast(e.message, 'danger');
    }
}

async function evictL2Cache() {
    try {
        await apiFetch('/admin/cache-stats/evict', { method: 'POST' });
        showToast('L2 Cache полностью очищен', 'info');
        loadCacheStats();
    } catch (e) {
        showToast(e.message, 'danger');
    }
}

// --- Chaos / Тесты отказов 2PC (только ADMIN) ---
async function loadChaosState() {
    const auth = getAuth();
    if (!auth || auth.role !== 'ADMIN') return;
    try {
        const c = await apiFetch('/admin/chaos');
        const dbSw = document.getElementById('chaosDbDownSwitch');
        const midSw = document.getElementById('chaosFailBetweenSwitch');
        if (dbSw) dbSw.checked = !!c.dbDown;
        if (midSw) midSw.checked = !!c.failBetweenSources;
    } catch (e) {
        console.error(e);
    }
}

async function toggleChaosDbDown() {
    const val = document.getElementById('chaosDbDownSwitch').checked;
    try {
        await apiFetch(`/admin/chaos?dbDown=${val}`, { method: 'POST' });
        showToast(val ? 'Имитация отказа БД ВКЛЮЧЕНА' : 'Имитация отказа БД ВЫКЛЮЧЕНА', val ? 'danger' : 'success');
    } catch (e) {
        showToast(e.message, 'danger');
        loadChaosState();
    }
}

async function toggleChaosFailBetween() {
    const val = document.getElementById('chaosFailBetweenSwitch').checked;
    try {
        await apiFetch(`/admin/chaos?failBetween=${val}`, { method: 'POST' });
        showToast(val ? 'Симуляция RuntimeException между БД и MinIO ВКЛЮЧЕНА' : 'Симуляция RuntimeException ВЫКЛЮЧЕНА', val ? 'danger' : 'success');
    } catch (e) {
        showToast(e.message, 'danger');
        loadChaosState();
    }
}

function downloadSampleJson() {
    const s = Math.floor(Math.random() * 100000) + 1000;
    const sample = [
        {
            name: "Импорт Работник А-" + s,
            salary: 120000,
            rating: 7,
            position: "MANAGER",
            status: "HIRED",
            coordinates: { x: s + 0.5, y: s + 1.0 },
            organization: {
                fullName: "ООО Импорт-Альфа " + s,
                type: "COMMERCIAL",
                annualTurnover: 5000000,
                employeesCount: 80,
                officialAddress: {
                    zipCode: "10" + s,
                    town: { x: s + 1, y: s + 2.5, z: s + 3.0, name: "Москва" }
                },
                postalAddress: null
            },
            person: {
                eyeColor: "BLUE",
                hairColor: "YELLOW",
                weight: 76.5,
                nationality: "USA",
                location: { x: s + 4, y: s + 5.0, z: s + 6.0, name: "Главный офис" }
            }
        },
        {
            name: "Импорт Работник Б-" + s,
            salary: 95000,
            rating: 4,
            position: "HUMAN_RESOURCES",
            status: "REGULAR",
            coordinates: { x: s + 10.0, y: s + 11.5 },
            organization: {
                fullName: "ГУП Импорт-Бета " + s,
                type: "GOVERNMENT",
                annualTurnover: 1200000,
                employeesCount: 35,
                officialAddress: {
                    zipCode: "19" + s,
                    town: { x: s + 7, y: s + 8.0, z: s + 9.0, name: "СПб" }
                },
                postalAddress: {
                    zipCode: "19" + (s + 1),
                    town: { x: s + 12, y: s + 13.0, z: s + 14.0, name: "СПб Центр" }
                }
            },
            person: {
                eyeColor: "RED",
                hairColor: null,
                weight: 62.0,
                nationality: "JAPAN",
                location: { x: s + 15, y: s + 16.0, z: s + 17.0, name: "Филиал" }
            }
        }
    ];

    const blob = new Blob([JSON.stringify(sample, null, 2)], { type: 'application/json' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = `workers-import-${s}.json`;
    a.click();
    URL.revokeObjectURL(a.href);
}