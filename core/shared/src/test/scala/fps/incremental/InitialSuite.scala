package fps.incremental

import munit.FunSuite

class InitialSuite extends FunSuite:
  test("get returns most recent value of state"):
    val state = Initial.Signal(1)
    assertEquals(state.get, 1)
    state.set(2)
    assertEquals(state.get, 2)
    state.update(_ + 4)
    assertEquals(state.get, 6)
