"""A player for the original server: joins a Forge 1.7.10 or 1.12.2 server in offline mode, goes through FML's handshake with the server's own mod
list, and stays until told to leave, so that the server writes a real player file. It does nothing but answer what keeps it joined."""

import json
import socket
import struct
import threading
import time
import zlib

PROTOCOLS = {"1.7.10": 5, "1.12.2": 340}


def varint(value):
    out = bytearray()
    value &= 0xFFFFFFFF
    while True:
        byte = value & 0x7F
        value >>= 7
        if value:
            out.append(byte | 0x80)
        else:
            out.append(byte)
            return bytes(out)


def string(text):
    data = text.encode("utf-8")
    return varint(len(data)) + data


def read_varint(data, at):
    value = shift = 0
    while True:
        byte = data[at]
        at += 1
        value |= (byte & 0x7F) << shift
        shift += 7
        if not byte & 0x80:
            return value, at


def read_string(data, at):
    length, at = read_varint(data, at)
    return data[at:at + length].decode("utf-8"), at + length


class Connection:
    def __init__(self, port):
        self.socket = socket.create_connection(("127.0.0.1", port), timeout=120)
        self.buffer = b""
        self.compressed = False
        self.sending = threading.Lock()

    def exactly(self, count):
        while len(self.buffer) < count:
            got = self.socket.recv(65536)
            if not got:
                raise ConnectionError("the server closed the connection")
            self.buffer += got
        data, self.buffer = self.buffer[:count], self.buffer[count:]
        return data

    def receive(self):
        """The next packet: its id and what follows."""
        length = shift = 0
        while True:
            byte = self.exactly(1)[0]
            length |= (byte & 0x7F) << shift
            shift += 7
            if not byte & 0x80:
                break
        data = self.exactly(length)
        if self.compressed:
            size, at = read_varint(data, 0)
            data = zlib.decompress(data[at:]) if size else data[at:]
        packet, at = read_varint(data, 0)
        return packet, data[at:]

    def send(self, packet, payload=b""):
        data = varint(packet) + payload
        if self.compressed:
            data = varint(0) + data
        with self.sending:
            self.socket.sendall(varint(len(data)) + data)

    def close(self):
        self.socket.close()


def handshake(connection, mc, port, state):
    connection.send(0, varint(PROTOCOLS[mc]) + string("localhost\0FML\0") + struct.pack(">H", port) + varint(state))


def mod_list(mc, port):
    """The mods the server says it has, as its entry in the server list does."""
    connection = Connection(port)
    try:
        handshake(connection, mc, port, 1)
        connection.send(0)
        status, _ = read_string(connection.receive()[1], 0)
        return [(m["modid"], m["version"]) for m in json.loads(status)["modinfo"]["modList"]]
    finally:
        connection.close()


class Player:
    """Joined while the object lives; {@code leave} disconnects. What went wrong is in {@code failed}."""

    def __init__(self, mc, port, name):
        self.old = mc.startswith("1.7")
        self.mods = mod_list(mc, port)
        self.connection = Connection(port)
        self.joined = threading.Event()
        self.failed = None
        self.leaving = False
        handshake(self.connection, mc, port, 2)
        self.connection.send(0, string(name))
        while True:
            packet, data = self.connection.receive()
            if packet == 2:
                break
            if packet == 3 and not self.old:
                self.connection.compressed = True
                continue
            raise ConnectionError("login refused: %r" % data[:300])
        self.thread = threading.Thread(target=self.stay, daemon=True)
        self.thread.start()
        threading.Thread(target=self.tick, daemon=True).start()

    def tick(self):
        """A 1.7.10 server only ticks a player (who then picks up what is given) when its client says where it is."""
        self.joined.wait()
        try:
            while not self.leaving and not self.failed:
                self.connection.send(0x03 if self.old else 0x0C, b"\x01")
                time.sleep(0.05)
        except OSError:
            pass

    def plugin(self, channel, payload):
        if self.old:
            self.connection.send(0x17, string(channel) + struct.pack(">H", len(payload)) + payload)
        else:
            self.connection.send(0x09, string(channel) + payload)

    def fml(self, message):
        """One step of FML's handshake: its messages are one byte of kind and what follows."""
        kind = message[0]
        if kind == 0:  # ServerHello
            channels = ["FML|HS", "FML", "FML|MP", "FORGE"]
            self.plugin("REGISTER", "\0".join(channels).encode())
            self.plugin("FML|HS", bytes([1, message[1]]))
            self.plugin("FML|HS", bytes([2]) + varint(len(self.mods)) + b"".join(string(m) + string(v) for m, v in self.mods))
        elif kind == 2:  # the server's mod list
            self.plugin("FML|HS", bytes([255, 2]))
        elif kind == 3:  # registry data, from 1.8 on in several messages
            if self.old or not message[1]:
                self.plugin("FML|HS", bytes([255, 3]))
        elif kind == 255:  # the server's acknowledgements
            if message[1] == 2:
                self.plugin("FML|HS", bytes([255, 4]))
            elif message[1] == 3:
                self.plugin("FML|HS", bytes([255, 5]))

    def stay(self):
        old = self.old
        try:
            while True:
                packet, data = self.connection.receive()
                if packet == (0x3F if old else 0x18):
                    channel, at = read_string(data, 0)
                    if old:
                        at += 3 if data[at] & 0x80 else 2
                    if channel == "FML|HS":
                        self.fml(data[at:])
                elif packet == (0x00 if old else 0x1F):
                    self.connection.send(0x00 if old else 0x0B, data)
                elif old and packet == 0x08:
                    x, eyes, z, yaw, pitch = struct.unpack(">dddff", data[:32])
                    self.connection.send(0x06, struct.pack(">ddddff?", x, eyes - 1.62, eyes, z, yaw, pitch, False))
                    self.joined.set()
                elif not old and packet == 0x2F:
                    x, y, z, yaw, pitch = struct.unpack(">dddff", data[:32])
                    number, _ = read_varint(data, 33)
                    self.connection.send(0x00, varint(number))
                    self.connection.send(0x0E, struct.pack(">dddff?", x, y, z, yaw, pitch, False))
                    self.joined.set()
                elif packet == (0x40 if old else 0x1A):
                    raise ConnectionError("disconnected: %r" % data[:300])
        except (OSError, ConnectionError, struct.error, IndexError, ValueError) as e:
            if not self.leaving:
                self.failed = e
                self.joined.set()

    def use(self):
        """Uses what is in the hand, as a right click into the air does."""
        if self.old:
            self.connection.send(0x08, struct.pack(">iBiBhBBB", -1, 255, -1, 255, -1, 0, 0, 0))
        else:
            self.connection.send(0x20, varint(0))

    def place(self, x, y, z):
        """A right click on the top of the block at x, y, z: places what is in the first hotbar slot there."""
        if self.old:
            self.connection.send(0x08, struct.pack(">iBiBhBBB", x, y, z, 1, -1, 8, 16, 8))
        else:
            position = (x & 0x3FFFFFF) << 38 | (y & 0xFFF) << 26 | (z & 0x3FFFFFF)
            self.connection.send(0x1F, struct.pack(">Q", position) + varint(1) + varint(0) + struct.pack(">fff", 0.5, 1.0, 0.5))

    def leave(self):
        self.leaving = True
        try:
            self.connection.socket.shutdown(socket.SHUT_RDWR)
        except OSError:
            pass
        self.connection.close()
