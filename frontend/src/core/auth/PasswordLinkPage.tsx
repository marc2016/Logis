import { useState, type FormEvent } from 'react'
import { useNavigate, useParams } from 'react-router'
import { useMutation, useQuery } from '@tanstack/react-query'
import { LandmarkIcon } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { FormError } from '@/components/FormError'
import { api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'

interface PasswordLink {
  username: string
  purpose: 'INVITE' | 'RESET' | 'FORGOT'
}

const INVALID = 'Der Link ist abgelaufen oder wurde schon benutzt.'

/** „Passwort festlegen“ from an invitation or reset link, without signing in (spec authentication). */
export function PasswordLinkPage() {
  const { token = '' } = useParams()
  const navigate = useNavigate()
  const url = `/api/auth/password-link/${encodeURIComponent(token)}`
  const { data: link, error, isLoading } = useQuery({ queryKey: ['password-link', token], queryFn: () => api<PasswordLink>(url), retry: false })
  const [password, setPassword] = useState('')
  const [repeat, setRepeat] = useState('')
  const [formError, setFormError] = useState<string | null>(null)

  const save = useMutation({
    mutationFn: () => api(url, { json: { password } }),
    onSuccess: () => navigate(`/login?benutzer=${encodeURIComponent(link!.username)}`, { replace: true }),
    onError: (err) => setFormError(errorMessage(err)),
  })

  function submit(e: FormEvent) {
    e.preventDefault()
    setFormError(null)
    if (password !== repeat) {
      setFormError('Die beiden Passwörter stimmen nicht überein.')
      return
    }
    save.mutate()
  }

  return (
    <div className="flex min-h-svh items-center justify-center bg-muted/40 p-4">
      <div className="w-full max-w-sm space-y-6">
        <div className="flex items-center justify-center gap-2 text-xl font-semibold">
          <LandmarkIcon className="size-6" /> Logis
        </div>
        <Card>
          <CardHeader>
            <CardTitle>Passwort festlegen</CardTitle>
            {link && (
              <CardDescription>
                {link.purpose === 'INVITE' ? 'Willkommen bei Logis! ' : ''}Dein Benutzername: <span className="font-medium text-foreground">{link.username}</span>
              </CardDescription>
            )}
          </CardHeader>
          <CardContent>
            {isLoading ? null : !link ? (
              <p role="alert" className="text-sm">
                {error ? INVALID : null} Bitte bei einem Admin einen neuen Link anfordern.
              </p>
            ) : (
              <form onSubmit={submit} className="space-y-4">
                <input type="text" name="username" autoComplete="username" value={link.username} readOnly hidden />
                <div className="space-y-2">
                  <Label htmlFor="pl-password">Neues Passwort</Label>
                  <Input id="pl-password" type="password" autoComplete="new-password" minLength={12} value={password} onChange={(e) => setPassword(e.target.value)} required autoFocus />
                  <p className="text-xs text-muted-foreground">Mindestens 12 Zeichen.</p>
                </div>
                <div className="space-y-2">
                  <Label htmlFor="pl-repeat">Passwort wiederholen</Label>
                  <Input id="pl-repeat" type="password" autoComplete="new-password" value={repeat} onChange={(e) => setRepeat(e.target.value)} required />
                </div>
                <FormError message={formError} />
                <Button type="submit" className="w-full" disabled={save.isPending}>
                  Passwort speichern
                </Button>
              </form>
            )}
          </CardContent>
        </Card>
      </div>
    </div>
  )
}
