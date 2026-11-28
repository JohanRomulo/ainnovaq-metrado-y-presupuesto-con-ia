import Image from "next/image";

import { messages } from "@/lib/messages";

export function Logo({ height = 28 }: { height?: number }) {
  return (
    <>
      <Image src="/logo-white.png" alt={messages.app.name} height={height} width={height} className="hidden w-auto dark:block" style={{ height }} priority />
      <Image src="/logo-black.png" alt={messages.app.name} height={height} width={height} className="w-auto dark:hidden" style={{ height }} priority />
    </>
  );
}
