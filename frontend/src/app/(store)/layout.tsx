import { FlashMessage } from "@/components/FlashMessage";
import { Footer } from "@/components/store/Footer";
import { Header } from "@/components/store/Header";
import { readFlash } from "@/lib/flash";

export default async function StoreLayout({ children }: { children: React.ReactNode }) {
  return (
    <>
      <Header />
      <main>
        <FlashMessage flash={await readFlash()} wrap />
        {children}
      </main>
      <Footer />
    </>
  );
}
