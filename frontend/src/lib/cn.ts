import { clsx, type ClassValue } from 'clsx'
import { twMerge } from 'tailwind-merge'

/** Combinazione classi con merge delle utilità Tailwind in conflitto. */
export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}
