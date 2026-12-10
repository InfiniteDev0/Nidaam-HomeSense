import { addPhotos, coverPhoto, removePhoto } from "@/lib/actions/admin";
import { photoUrl } from "@/lib/art";

/**
 * Photos for one product on its edit page. Plain forms, so it works without JavaScript too.
 * The first photo is the cover; with none, the store keeps drawing the illustration.
 */
export function PhotoPanel({ id, photos }: { id: string; photos: string[] }) {
  return (
    <section className="panel photo-panel">
      <h2>Photos</h2>
      <p className="small muted">
        {photos.length === 0
          ? "No photos yet: the store shows the illustration."
          : `${photos.length} of 6. The first one is the cover, shown on product cards and in the cart.`}
      </p>
      {photos.length > 0 && (
        <ul className="photo-grid">
          {photos.map((name, index) => (
            <li key={name}>
              <img src={photoUrl(name)} alt={index === 0 ? "Cover photo" : `Photo ${index + 1}`} width={160} height={120} />
              <div className="photo-actions">
                {index === 0 ? (
                  <span className="small muted">Cover</span>
                ) : (
                  <form action={coverPhoto}>
                    <input type="hidden" name="id" value={id} />
                    <input type="hidden" name="name" value={name} />
                    <button className="btn secondary small" type="submit">Make cover</button>
                  </form>
                )}
                <form action={removePhoto}>
                  <input type="hidden" name="id" value={id} />
                  <input type="hidden" name="name" value={name} />
                  <button className="btn danger small" type="submit">Remove</button>
                </form>
              </div>
            </li>
          ))}
        </ul>
      )}
      {photos.length < 6 && (
        <form action={addPhotos} className="photo-upload">
          <input type="hidden" name="id" value={id} />
          <label htmlFor="photo-files" className="small">JPG, PNG or WebP, up to 6 MB each</label>
          <input id="photo-files" name="files" type="file" accept="image/jpeg,image/png,image/webp" multiple required />
          <button className="btn small" type="submit">Upload</button>
        </form>
      )}
    </section>
  );
}
