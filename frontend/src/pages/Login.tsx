import { useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { api, useAction, writeSession, type Session } from '../api'
import { Button, Field, Page, Problem } from '../ui'

export default function Login() {
  const [phone, setPhone] = useState('')
  const [code, setCode] = useState('')
  const [challengeId, setChallengeId] = useState<string | null>(null)
  const { busy, error, run } = useAction()
  const navigate = useNavigate()
  const next = useSearchParams()[0].get('next')
  const send = () => run(async () => {
    const r = await api<{ challengeId: string }>('/auth/otp', 'POST', { phone: '+91' + phone })
    setChallengeId(r.challengeId)
  })
  const verify = () => run(async () => {
    writeSession(await api<Session>('/auth/verify', 'POST', { challengeId, code }))
    navigate(next?.startsWith('/') && !next.startsWith('//') ? next : '/', { replace: true })
  })
  return (
    <Page title="Log in">
      <form className="max-w-sm space-y-4" onSubmit={(e) => { e.preventDefault(); void (challengeId ? verify() : send()) }}>
        {challengeId
          ? <Field label={`Code sent to +91 ${phone}`} inputMode="numeric" autoComplete="one-time-code" autoFocus required pattern="[0-9]{6}" maxLength={6} value={code} onChange={(e) => setCode(e.target.value)} />
          : <Field label="Mobile number (+91)" type="tel" autoComplete="tel-national" autoFocus required pattern="[6-9][0-9]{9}" maxLength={10} title="10-digit Indian mobile number" value={phone} onChange={(e) => setPhone(e.target.value.replace(/\D/g, ''))} />}
        <Problem error={error} />
        <div className="flex gap-2">
          <Button type="submit" disabled={busy}>{challengeId ? 'Log in' : 'Send code'}</Button>
          {challengeId && <Button quiet onClick={() => { setChallengeId(null); setCode('') }}>Change number</Button>}
        </div>
      </form>
    </Page>
  )
}
