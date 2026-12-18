import { useEffect, useState } from 'react'
import { translate } from './i18n'
import './CaptchaWidget.css'

export interface CaptchaProof {
  id: string
  proof: string
}

interface Challenge {
  id: string
  challenge: string
  difficulty: number
  expiresInSeconds: number
}

async function solveChallenge(challenge: Challenge) {
  const encoder = new TextEncoder()
  for (let nonce = 0; nonce < Number.MAX_SAFE_INTEGER; nonce++) {
    const bytes = await crypto.subtle.digest(
      'SHA-256',
      encoder.encode(`${challenge.challenge}:${nonce}`),
    )
    const digest = new Uint8Array(bytes)
    let remaining = challenge.difficulty
    let valid = true
    for (const byte of digest) {
      if (remaining >= 2) {
        if (byte !== 0) {
          valid = false
          break
        }
        remaining -= 2
      } else if (remaining === 1) {
        if ((byte & 0xf0) !== 0) valid = false
        break
      } else {
        break
      }
    }
    if (valid) return String(nonce)
    if (nonce % 128 === 0) await new Promise<void>((resolve) => setTimeout(resolve, 0))
  }
  throw new Error('CAPTCHA challenge could not be solved')
}

export function CaptchaWidget({
  onVerified,
}: {
  onVerified: (proof: CaptchaProof | null) => void
}) {
  const [challenge, setChallenge] = useState<Challenge | null>(null)
  const [loading, setLoading] = useState(true)
  const [solving, setSolving] = useState(false)
  const [verified, setVerified] = useState(false)
  const [error, setError] = useState('')
  const [challengeRequest, setChallengeRequest] = useState(0)

  useEffect(() => {
    let active = true
    fetch('/api/captcha/challenge')
      .then(async (response) => {
        if (!response.ok) throw new Error('CAPTCHA challenge unavailable')
        return await response.json() as Challenge
      })
      .then((value) => { if (active) setChallenge(value) })
      .catch(() => { if (active) setError(translate('โหลด CAPTCHA ไม่สำเร็จ กรุณาลองใหม่', 'Could not load CAPTCHA. Please retry.')) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [challengeRequest])

  function retryChallenge() {
    setLoading(true)
    setError('')
    setChallenge(null)
    setChallengeRequest((request) => request + 1)
  }

  async function handleToggle(checked: boolean) {
    if (!checked) {
      setVerified(false)
      onVerified(null)
      return
    }
    if (!challenge) return
    setError('')
    setSolving(true)
    try {
      const proof = await solveChallenge(challenge)
      setVerified(true)
      onVerified({ id: challenge.id, proof })
    } catch {
      setError(translate('ยืนยัน CAPTCHA ไม่สำเร็จ กรุณาลองใหม่', 'CAPTCHA verification failed. Please retry.'))
    } finally {
      setSolving(false)
    }
  }

  return (
    <div className={`captcha-widget${verified ? ' is-verified' : ''}`}>
      <label className="captcha-check">
        <input
          type="checkbox"
          checked={verified}
          disabled={loading || solving || !challenge}
          onChange={(event) => void handleToggle(event.target.checked)}
        />
        <span className="captcha-checkbox" aria-hidden="true">{verified ? '✓' : ''}</span>
        <span className="captcha-label">
          <strong>{translate('ฉันไม่ใช่บอท', "I'm not a robot")}</strong>
          <small>
            {loading
              ? translate('กำลังเตรียมการตรวจสอบ...', 'Preparing verification...')
              : solving
                ? translate('กำลังตรวจสอบอุปกรณ์...', 'Verifying this browser...')
                : verified
                  ? translate('ยืนยันแล้ว', 'Verified')
                  : translate('กดเพื่อยืนยันและดำเนินการต่อ', 'Click to verify and continue')}
          </small>
        </span>
        <span className="captcha-brand"><span>◈</span> CAPTCHA</span>
      </label>
      {error && (
        <div className="captcha-error" role="alert">
          <span>{error}</span>
          <button type="button" onClick={retryChallenge}>
            {translate('ลองอีกครั้ง', 'Try again')}
          </button>
        </div>
      )}
    </div>
  )
}
