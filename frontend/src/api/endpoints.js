import { api } from './client'

/**
 * Backend endpoint'leri tek dosyada toplandı.
 * Sayfalar doğrudan axios çağırmak yerine buradaki fonksiyonları kullanır --
 * böylece bir yol değişirse tek yerden güncellenir.
 */

/**
 * Boş string / null / undefined değerleri sorgudan atar.
 * Aksi halde "?search=" gibi boş bir parametre gider ve backend bunu
 * "boş metin ara" diye yorumlayabilir.
 */
function cleanParams(params) {
  return Object.fromEntries(
    Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== ''),
  )
}

// --- Aday (read-only) ---

/** Giriş yapan adayın kendi sonuçları. TC no backend'de JWT'den okunur. */
export function fetchMyResults() {
  return api.get('/api/candidate/results').then((r) => r.data)
}

// --- Admin: sınavlar ---

/**
 * Sayfalı sınav listesi.
 * Yanıt: { content, page, size, totalElements, totalPages, first, last }
 * Boş/undefined filtreler sorguya hiç eklenmez -- backend "filtre yok" saysın diye.
 */
export function fetchExams(params = {}) {
  return api.get('/api/admin/exams', { params: cleanParams(params) }).then((r) => r.data)
}

export function createExam(payload) {
  return api.post('/api/admin/exams', payload).then((r) => r.data)
}

export function updateExam(id, payload) {
  return api.put(`/api/admin/exams/${id}`, payload).then((r) => r.data)
}

export function deleteExam(id) {
  return api.delete(`/api/admin/exams/${id}`)
}

// --- Admin: sınav sonuçları ---

/** Sayfalı sınav sonucu listesi. Yanıt şekli fetchExams ile aynı. */
export function fetchExamResults(params = {}) {
  return api.get('/api/admin/exam-results', { params: cleanParams(params) }).then((r) => r.data)
}

export function createExamResult(payload) {
  return api.post('/api/admin/exam-results', payload).then((r) => r.data)
}

export function updateExamResult(id, payload) {
  return api.put(`/api/admin/exam-results/${id}`, payload).then((r) => r.data)
}

export function deleteExamResult(id) {
  return api.delete(`/api/admin/exam-results/${id}`)
}

/**
 * Bir kaydın açık TC kimlik numarası.
 *
 * Liste ucu TC'yi maskeli döndürür (*********01); tamamı ayrı bir istek
 * gerektirir ve bu istek sunucuda denetim kaydına düşer. Bu yüzden ancak
 * gerektiğinde çağrılır, listeyle birlikte peşinen çekilmez.
 */
export function revealExamResultTcNo(id) {
  return api.get(`/api/admin/exam-results/${id}/tc-no`).then((r) => r.data)
}

/** Excel ile toplu sonuç yükleme. Backend alan adı olarak "file" bekler. */
export function importExamResults(file) {
  const formData = new FormData()
  formData.append('file', file)
  return api
    .post('/api/admin/exam-results/import', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    })
    .then((r) => r.data)
}
