import React, { useState, useEffect } from 'react'
import { Package } from 'lucide-react'
import { cn, resolveBarangImageSrc } from '@/lib/utils'

interface ProductImageProps {
  src?: string | null
  alt: string
  className?: string
  imgClassName?: string
  fallbackIcon?: React.ReactNode
}

export function ProductImage({
  src,
  alt,
  className,
  imgClassName,
  fallbackIcon,
}: ProductImageProps) {
  const resolvedSrc = resolveBarangImageSrc(src)
  const [hasError, setHasError] = useState(false)

  useEffect(() => {
    setHasError(false)
  }, [resolvedSrc])

  return (
    <div
      className={cn(
        'relative overflow-hidden flex items-center justify-center bg-slate-100 dark:bg-slate-800',
        className
      )}
    >
      {resolvedSrc && !hasError ? (
        <img
          src={resolvedSrc}
          alt={alt}
          loading="lazy"
          decoding="async"
          onError={() => setHasError(true)}
          className={cn('w-full h-full object-cover', imgClassName)}
        />
      ) : (
        fallbackIcon ?? <Package className="w-6 h-6 text-slate-400 dark:text-slate-500" />
      )}
    </div>
  )
}
