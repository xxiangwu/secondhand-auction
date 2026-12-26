import axios from 'axios'
import { authState, clearAdminAuth, clearUserAuth, recordApiLog, toast } from '../utils/store'

function handleUnauthorized(scope) {
  if (scope === 'admin') {
    if (authState.adminToken) {
      clearAdminAuth()
      window.location.hash = '#/admin/login'
    }
  } else {
    if (authState.userToken) {
      clearUserAuth()
      window.location.hash = '#/login'
    }
  }
}

function createClient(scope) {
  const client = axios.create({
    baseURL: '/api',
    timeout: 15000
  })

  client.interceptors.request.use((config) => {
    config._startAt = Date.now()
    const token = scope === 'admin' ? authState.adminToken : authState.userToken
    if (token) {
      config.headers = config.headers || {}
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  })

  client.interceptors.response.use(
    (response) => {
      const cfg = response.config
      const durationMs = Date.now() - (cfg._startAt || Date.now())
      const body = response.data
      const isResultObj = body && typeof body === 'object' && 'code' in body
      const ok = !isResultObj || body.code === 200

      recordApiLog({
        scope,
        method: (cfg.method || 'GET').toUpperCase(),
        url: cfg.url,
        httpStatus: response.status,
        bizCode: isResultObj ? body.code : response.status,
        ok,
        durationMs,
        reqPayload: cfg.data instanceof FormData ? '[FormData 文件上传]' : cfg.data || cfg.params || null,
        resBody: body
      })

      if (isResultObj && body.code !== 200) {
        if (body.code === 401) {
          handleUnauthorized(scope)
        }
        const msg = `[${body.code}] ${body.message || '业务请求失败'}`
        if (httpStatus === 401 || resBody?.code === 401) {
        handleUnauthorized(scope)
      }
      if (!cfg.silentError) {
          toast.error(msg)
        }
        const err = new Error(msg)
        err.code = body.code
        err.raw = body
        return Promise.reject(err)
      }

      return isResultObj ? body.data : body
    },
    (error) => {
      const cfg = error.config || {}
      const durationMs = Date.now() - (cfg._startAt || Date.now())
      const httpStatus = error.response ? error.response.status : 0
      const resBody = error.response ? error.response.data : error.message

      recordApiLog({
        scope,
        method: (cfg.method || 'GET').toUpperCase(),
        url: cfg.url || '',
        httpStatus,
        bizCode: resBody?.code ?? httpStatus,
        ok: false,
        durationMs,
        reqPayload: cfg.data instanceof FormData ? '[FormData 文件上传]' : cfg.data || cfg.params || null,
        resBody
      })

      let msg = ''
      if (!error.response) {
        msg = '无法连接后端服务（请确认 auction-server 已在 8080 端口启动）'
      } else if (httpStatus === 404) {
        msg = `后端尚未实现接口 (404)：${(cfg.method || 'GET').toUpperCase()} ${cfg.url}`
      } else if (resBody?.message) {
        msg = `[${resBody.code || httpStatus}] ${resBody.message}`
      } else {
        msg = `请求失败 (HTTP ${httpStatus})：${cfg.url}`
      }

      if (httpStatus === 401 || resBody?.code === 401) {
        handleUnauthorized(scope)
      }
      if (!cfg.silentError) {
        toast.error(msg)
      }
      return Promise.reject(error)
    }
  )

  return client
}

export const userHttp = createClient('user')
export const adminHttp = createClient('admin')
