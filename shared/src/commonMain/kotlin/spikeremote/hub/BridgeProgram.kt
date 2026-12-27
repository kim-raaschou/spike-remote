package spikeremote.hub

object BridgeProgram {
    const val FILE_NAME = "program.py"

    val source: String = """
import hub, motor, device, runloop, json
from hub import port, light_matrix

PORTS = {'A': port.A, 'B': port.B, 'C': port.C, 'D': port.D, 'E': port.E, 'F': port.F}
WATCHDOG_TICKS = 50
SCAN_TICKS = 100
tunnel = hub.config['module_tunnel']
inbox = []
failed = set()
stopped = {}
running = {}
held = ''
wheels = ''
acceleration = 1000

def reply(obj):
    try:
        tunnel.send((json.dumps(obj) + '\n').encode())
    except Exception:
        pass

def received(data):
    try:
        if not isinstance(data, str):
            data = bytes(data).decode('utf-8')
        for line in data.split('\n'):
            if line.strip():
                inbox.append(json.loads(line))
    except Exception as e:
        reply({'error': str(e)})

def stop_port(name):
    mode = motor.HOLD if name in held else motor.BRAKE
    running.pop(name, None)
    if stopped.get(name) != mode:
        motor.stop(PORTS[name], stop=mode)
        stopped[name] = mode

def stop_all():
    for name in PORTS:
        try:
            stop_port(name)
        except Exception:
            pass

def drive(speeds):
    for name, value in speeds.items():
        p = PORTS.get(name)
        if p is None:
            continue
        value = int(value)
        try:
            if value == 0:
                stop_port(name)
            else:
                stopped.pop(name, None)
                if running.get(name) != value:
                    motor.run(p, value, acceleration=acceleration if name in wheels else 1000)
                    running[name] = value
            failed.discard(name)
        except Exception as e:
            if name not in failed:
                failed.add(name)
                reply({'error': 'port ' + name + ': ' + str(e)})

def scan():
    found = {}
    for name, p in PORTS.items():
        try:
            kind = device.id(p)
            if kind > 0:
                found[name] = kind
        except Exception:
            pass
    return found

async def main():
    global held, wheels, acceleration
    tunnel.callback(received)
    try:
        light_matrix.show_image(light_matrix.IMAGE_HAPPY)
    except Exception:
        pass
    reply({'ready': 1})
    idle = 0
    ticks = 0
    known = None
    while True:
        if ticks == 0:
            ticks = SCAN_TICKS
            found = scan()
            if found != known:
                known = found
                stopped.clear()
                running.clear()
                reply({'ports': found})
        if inbox:
            idle = 0
            speeds = {}
            while inbox:
                command = inbox.pop(0)
                if 'm' in command:
                    held = command.get('h', '')
                    wheels = command.get('w', '')
                    acceleration = command.get('a', 1000)
                    speeds.update(command['m'])
                if command.get('s'):
                    speeds = {}
                    stop_all()
                if 'p' in command:
                    reply({'p': command['p']})
            drive(speeds)
        else:
            idle += 1
            if idle == WATCHDOG_TICKS:
                stop_all()
            ticks -= 1
            await runloop.sleep_ms(10)

runloop.run(main())
""".trimStart()
}
