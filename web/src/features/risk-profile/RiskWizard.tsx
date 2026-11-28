import { useEffect, useMemo, useState } from 'react'
import { ArrowLeft, ArrowRight } from 'lucide-react'
import { $api, queryClient } from '@/api/query'
import { fmt } from '@/components/charts/format'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Progress } from '@/components/ui/progress'
import { cn } from '@/lib/utils'
import { BAND_LABEL, FLAG_TEXT } from './labels'

type Props = { accountId: number; accountName?: string; open: boolean; onOpenChange: (open: boolean) => void }

/** Per-account risk-tolerance wizard (docs/risk-profile.md): intro, one question per screen, then the result. */
export function RiskWizard({ accountId, accountName, open, onOpenChange }: Props) {
  const q = $api.useQuery('get', '/api/v1/risk-profile/questionnaire', {}, { enabled: open, staleTime: Infinity })
  const existing = $api.useQuery('get', '/api/v1/accounts/{accountId}/risk-profile', { params: { path: { accountId } } }, { enabled: open, retry: false })
  const save = $api.useMutation('put', '/api/v1/accounts/{accountId}/risk-profile', {
    onSuccess: () => queryClient.invalidateQueries({ predicate: (k) => JSON.stringify(k.queryKey).includes('risk-') }),
  })
  const questions = q.data?.questions ?? []
  const [step, setStep] = useState(-1) // -1 intro, 0..n-1 questions, n result
  const [answers, setAnswers] = useState<Record<string, string>>({})

  // Reset only when the dialog opens; saving refetches the profile and must not jump back to the intro.
  useEffect(() => {
    if (!open) return
    setStep(-1); save.reset(); setAnswers({})
  }, [open]) // eslint-disable-line react-hooks/exhaustive-deps
  // Prefill a retake with the stored answers, once they arrive, while still on the intro.
  useEffect(() => {
    if (open && step === -1 && existing.data) setAnswers(existing.data.answers)
  }, [existing.data]) // eslint-disable-line react-hooks/exhaustive-deps

  const n = questions.length
  const current = questions[step]
  const part = q.data?.parts.find((p) => p.id === current?.part)
  const result = save.data
  const done = step === n && result

  const choose = (optionId: string) => {
    const next = { ...answers, [current.id]: optionId }
    setAnswers(next)
    if (step < n - 1) setTimeout(() => setStep((s) => s + 1), 160)
    else submit(next)
  }
  const submit = (a: Record<string, string>) => { setStep(n); save.mutate({ params: { path: { accountId } }, body: { questionnaireVersion: q.data!.version, answers: a } }) }
  const jumpTo = (id: string) => setStep(questions.findIndex((x) => x.id === id))
  const answered = useMemo(() => questions.filter((x) => answers[x.id]).length, [questions, answers])

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="gap-0 p-0 sm:max-w-xl">
        {step >= 0 && step < n && <Progress value={((step + 1) / n) * 100} className="h-1 rounded-none" aria-label={`Question ${step + 1} of ${n}`} />}
        <div className="p-6">
          {step === -1 && (
            <>
              <DialogHeader className="text-left">
                <p className="eyebrow">Risk tolerance{accountName ? ` · ${accountName}` : ''}</p>
                <DialogTitle className="font-serif text-4xl font-normal tracking-[-0.02em]">How much risk fits this account?</DialogTitle>
                <DialogDescription className="text-[15px] leading-relaxed">
                  {questions.length || 15} short questions in three parts, about {q.data?.estimatedMinutes ?? 4} minutes. We measure two things: what this account can afford to lose, and what you can stomach. The lower one wins.
                </DialogDescription>
              </DialogHeader>
              <ol className="mt-5 grid gap-2 text-sm">
                {(q.data?.parts ?? []).map((p) => (
                  <li key={p.id} className="flex items-center gap-3 rounded-md border px-3 py-2.5">
                    <span className="grid size-7 place-items-center rounded-full bg-accent text-xs font-medium text-accent-foreground">{p.id}</span>
                    <span>{p.title}</span>
                    <span className="ml-auto text-xs text-muted-foreground">{questions.filter((x) => x.part === p.id).length} questions</span>
                  </li>
                ))}
              </ol>
              <p className="mt-4 text-xs text-muted-foreground">{q.data?.disclaimer}</p>
              <div className="mt-6 flex justify-between gap-2">
                <Button variant="ghost" onClick={() => onOpenChange(false)}>Not now</Button>
                <Button onClick={() => setStep(0)} disabled={!n}>{existing.data ? 'Retake' : 'Start'} <ArrowRight /></Button>
              </div>
            </>
          )}

          {current && step < n && (
            <div key={current.id} className="page-in">
              <div>
                <p className="eyebrow">Part {current.part} · {part?.title} · {step + 1} of {n}</p>
                <h2 className="mt-3 text-xl leading-snug font-medium tracking-[-0.015em]">{current.text}</h2>
                {current.note && <p className="mt-2 text-sm text-muted-foreground">{current.note}</p>}
                <div role="radiogroup" aria-label={current.text} className="mt-5 grid gap-2">
                  {current.options.map((o) => {
                    const on = answers[current.id] === o.id
                    return (
                      <button key={o.id} type="button" role="radio" aria-checked={on} onClick={() => choose(o.id)}
                        className={cn('flex min-h-11 items-center gap-3 rounded-md border px-4 py-2.5 text-left text-[15px] transition-[border-color,background-color] duration-200 ease-[var(--ease-expo)]',
                          on ? 'border-primary bg-accent text-accent-foreground' : 'hover:border-foreground/30 hover:bg-muted/50')}>
                        <span className={cn('size-4 shrink-0 rounded-full border-2', on ? 'border-primary bg-primary shadow-[inset_0_0_0_2px_var(--card)]' : 'border-muted-foreground/40')} />
                        {o.label}
                      </button>
                    )
                  })}
                </div>
              </div>
              <div className="mt-6 flex justify-between gap-2">
                <Button variant="ghost" onClick={() => setStep((s) => s - 1)}><ArrowLeft /> Back</Button>
                {step < n - 1
                  ? <Button variant="outline" disabled={!answers[current.id]} onClick={() => setStep((s) => s + 1)}>Next <ArrowRight /></Button>
                  : <Button disabled={answered < n} onClick={() => submit(answers)}>See my result</Button>}
              </div>
            </div>
          )}

          {step === n && !done && <p className="py-16 text-center text-sm text-muted-foreground">{save.isError ? 'Could not save your answers. Go back and try again.' : 'Scoring your answers…'}</p>}

          {done && result && (
            <div className="page-in">
              <div>
                <p className="eyebrow">Your result</p>
                <DialogTitle className="mt-2 font-serif text-4xl font-normal tracking-[-0.02em]">{BAND_LABEL[result.band]} tolerance</DialogTitle>
                <DialogDescription className="mt-2 text-[15px]">
                  Score {result.toleranceScore} of 100, limited by {result.limitedBy === 'CAPACITY' ? 'what this account can afford' : 'what you can stomach'}.
                </DialogDescription>
              </div>
              <div className="mt-5 grid gap-4">
                {([['Can afford (capacity)', result.capacityScore, 'CAPACITY'], ['Can stomach (willingness)', result.willingnessScore, 'WILLINGNESS']] as const).map(([label, v, k]) => (
                  <div key={k} className="space-y-1.5">
                    <div className="flex justify-between text-sm"><span>{label}{result.limitedBy === k && <Badge variant="outline" className="ml-2">sets the limit</Badge>}</span><span className="tabular-nums">{v}</span></div>
                    <Progress value={v} className={result.limitedBy === k ? '' : '[&>div]:bg-chart-3'} />
                  </div>
                ))}
              </div>
              <dl className="mt-5 grid grid-cols-2 gap-px overflow-hidden rounded-lg border bg-border">
                <div className="bg-card px-4 py-3"><dt className="eyebrow">Largest fall you can accept</dt><dd className="mt-1 text-2xl font-medium tabular-nums">{fmt.pct(result.maxDrawdown, 0)}</dd></div>
                <div className="bg-card px-4 py-3"><dt className="eyebrow">Target yearly swings</dt><dd className="mt-1 text-2xl font-medium tabular-nums">{fmt.pct(result.targetVolatility, 0)}</dd></div>
              </dl>
              {result.flags.length > 0 && (
                <ul className="mt-5 space-y-2">
                  {result.flags.map((f) => (
                    <li key={f} className="rounded-md border border-warning/40 bg-amber-50 px-3 py-2 text-sm text-amber-900">
                      {FLAG_TEXT[f].text}
                      {FLAG_TEXT[f].question && <button className="ml-1 font-medium underline-offset-4 hover:underline" onClick={() => jumpTo(FLAG_TEXT[f].question!)}>Change answer</button>}
                    </li>
                  ))}
                </ul>
              )}
              <p className="mt-4 text-xs text-muted-foreground">We will ask again {result.reviewDueAt ? `after ${fmt.date(result.reviewDueAt)}` : 'in twelve months'}, or sooner if your situation changes. {q.data?.disclaimer}</p>
              <div className="mt-6 flex justify-end"><Button onClick={() => onOpenChange(false)}>Done</Button></div>
            </div>
          )}
        </div>
      </DialogContent>
    </Dialog>
  )
}
