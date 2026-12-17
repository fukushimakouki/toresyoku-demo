package com.example.toresyoku.support;

import java.net.InetSocketAddress;
import java.net.Socket;

import org.junit.jupiter.api.Assumptions;

/** DBを立てていない環境でテストを落とさないための判定。 */
public final class Databases {

    private Databases() {
    }

    /** localhost:3306 に繋がらなければテストをスキップする。 */
    public static void assumeRunning() {
        boolean reachable;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", 3306), 500);
            reachable = true;
        } catch (Exception e) {
            reachable = false;
        }
        Assumptions.assumeTrue(reachable,
                "localhost:3306 に繋がらないためスキップします（XAMPP の MySQL を Start してください）");
    }
}

