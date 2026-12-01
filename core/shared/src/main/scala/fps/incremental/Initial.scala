package fps.incremental

object Initial:
  trait Signal[A]:
    self =>

    def get: A

    def map[B](f: A => B): Signal[B] =
      new Signal[B]:
        def get: B = f(self.get)

    def product[B](that: Signal[B]): Signal[(A, B)] =
      new Signal[(A, B)]:
        def get: (A, B) = (self.get, that.get)

  class State[A](initialValue: A) extends Signal[A]:
    private var value: A = initialValue

    def get: A = value

    def set(newValue: A): Unit =
      value = newValue

    def update(f: A => A): Unit =
      value = f(value)

  object Signal:
    def apply[A](value: A): State[A] =
      State(value)
