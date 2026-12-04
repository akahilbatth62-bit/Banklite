import type { ReactNode } from 'react';

/**
 * role="alert" makes screen readers announce errors immediately; role="status" is the polite
 * version for success messages.
 */
export function Alert({ kind, children, testId }: { kind: 'error' | 'success' | 'info'; children: ReactNode; testId?: string }) {
  return (
    <div className={`alert alert--${kind}`} role={kind === 'error' ? 'alert' : 'status'} data-testid={testId ?? `alert-${kind}`}>
      {children}
    </div>
  );
}
