interface FormFieldsOptions<F extends string, E> {
  /** The id of the form, from useId: the fields are `<formId>-<name>`, their errors `<formId>-<name>-error`. */
  formId: string;
  /** The fields in the order of the form, to put the focus on the first one in error. */
  order: readonly F[];
  /** All the errors of the values, to block the submission. */
  found: Partial<Record<F, E>>;
  /** The errors shown, once the field is edited or the form submitted. */
  shown: Partial<Record<F, E>>;
  /** The text of an error. */
  message: (error: E) => string;
  /** The class of the error text. */
  errorClassName: string;
}

/**
 * The accessible fields of a form: the id and error attributes of a field, its error text, and the focus on the first
 * field in error when the form is submitted.
 */
export function formFields<F extends string, E>({
  formId,
  order,
  found,
  shown,
  message,
  errorClassName,
}: FormFieldsOptions<F, E>) {
  return {
    /** The id, aria-invalid and aria-describedby of a field. */
    described: (name: F) => {
      return {
        id: `${formId}-${name}`,
        'aria-invalid': shown[name] !== undefined,
        'aria-describedby': shown[name] === undefined ? undefined : `${formId}-${name}-error`,
      };
    },

    /** The error text of a field, if it has one. */
    errorMessage: (name: F) => {
      const error = shown[name];
      return (
        error !== undefined && (
          <span id={`${formId}-${name}-error`} className={errorClassName}>
            {message(error)}
          </span>
        )
      );
    },

    /** Puts the focus on the first field in error, and tells whether there was one. */
    focusFirstInvalid: (): boolean => {
      const firstInvalid = order.find((field) => found[field] !== undefined);
      if (firstInvalid === undefined) {
        return false;
      }
      document.getElementById(`${formId}-${firstInvalid}`)?.focus();
      return true;
    },
  };
}
