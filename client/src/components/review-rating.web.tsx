import styles from './review-rating.module.css';

export default function ReviewRating({ value, onChange }: { value: number | null; onChange: (rating: number) => void }) {
  return (
    <fieldset className={styles.group}>
      <legend className={styles.legend}>Rating (1–10)</legend>
      <div className={styles.options}>
        {Array.from({ length: 10 }, (_, index) => index + 1).map(rating => (
          <label className={styles.option} key={rating}>
            <input className={styles.input} type="radio" name="review-rating" value={rating}
              aria-label={`${rating} out of 10`} checked={value === rating} onChange={() => onChange(rating)} />
            <span>{rating}</span>
          </label>
        ))}
      </div>
    </fieldset>
  );
}
