import { Signal, effect, signal } from '@angular/core';

/** The free server sleeps when unused and takes up to a minute to wake: said after a few seconds of waiting. */
export const WAKING = 'השרת מתעורר אחרי מנוחה. זה יכול לקחת עד דקה, אין צורך ללחוץ שוב.';

/** True once `waiting` has lasted `ms`. Call in an injection context (a component's field). */
export function slowAfter(waiting: Signal<boolean>, ms = 4000): Signal<boolean> {
  const slow = signal(false);
  effect((onCleanup) => {
    if (!waiting()) {
      slow.set(false);
      return;
    }
    const timer = setTimeout(() => slow.set(true), ms);
    onCleanup(() => clearTimeout(timer));
  });
  return slow;
}
