import { cn } from '@/lib/utils'

/** The app icon. Decorative: the name „Logis“ always stands next to it. */
export function Logo({ className }: { className?: string }) {
  return <img src="/favicon.svg" alt="" className={cn('size-8 shrink-0', className)} />
}
