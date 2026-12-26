import React, { useEffect, useState } from 'react'
import { apiJson } from './api'
import { Icon } from './Icons'

export function useData(...paths) {
  const key = JSON.stringify(paths)
  const [revision, refresh] = useState(0)
  const [state, set] = useState({})
  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    const urls = JSON.parse(key)
    if (urls.every(Boolean)) Promise.all(urls.map(path => apiJson('/api/v1/' + path, { signal })))
      .then(data => { if (!signal.aborted) set({ key, revision, data }) })
      .catch(e => { if (!signal.aborted) set({ key, revision, status: e.status, error: e.status === 503
        ? 'Analytics is unavailable. Check that ClickHouse is running and analytics is enabled.' : e.message }) })
    return () => controller.abort()
  }, [key, revision])
  return { ...(state.key === key && state.revision === revision ? state : {}), retry: () => refresh(n => n + 1) }
}

export function Status({ load }) {
  return load.error ? <div role="alert" className="th-error">{load.error} <button type="button" onClick={load.retry}>Retry</button></div>
    : <div className="tw-loading" role="status"><span className="loading-spinner"/> Loading…</div>
}

export function Heading({ title, caption, children }) {
  return <header className="th-between"><div><div className="section-kicker"><span/> {caption}</div>
    <h1 className="th-title">{title}</h1></div>{children}</header>
}

export function Stats({ items }) {
  return <div className="th-stats">{items.map(([name, value, icon, note]) =>
    <div key={name}><span><Icon name={icon} size={17}/>{name}</span><strong>{value}</strong>{note && <small>{note}</small>}</div>)}</div>
}
