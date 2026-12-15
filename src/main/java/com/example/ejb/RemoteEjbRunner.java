package com.example.ejb;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import javax.naming.Context;
import javax.naming.InitialContext;

/** Runs in a separate JVM with GlassFish libraries, outside Tomcat's classpath. */
public class RemoteEjbRunner {
    public static void main(String[] args) throws Exception {
        Properties settings = new Properties();
        try (var reader = Files.newBufferedReader(Path.of(args[0]), StandardCharsets.UTF_8)) {
            settings.load(reader);
        }
        System.setProperty("org.omg.CORBA.ORBInitialHost", settings.getProperty("host"));
        System.setProperty("org.omg.CORBA.ORBInitialPort", settings.getProperty("port", "3700"));
        Properties environment = new Properties();
        environment.setProperty(Context.INITIAL_CONTEXT_FACTORY,
                "com.sun.enterprise.naming.SerialInitContextFactory");
        System.err.println("Looking up " + settings.getProperty("jndi.name"));
        Context context = new InitialContext(environment);
        try {
            Object reference = context.lookup(settings.getProperty("jndi.name"));
            if (!(reference instanceof CalculatorRemote)) {
                reference = Class.forName("javax.rmi.PortableRemoteObject")
                        .getMethod("narrow", Object.class, Class.class)
                        .invoke(null, reference, CalculatorRemote.class);
            }
            String expression = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
            System.err.println("Calling CalculatorRemote.calculate");
            String result = ((CalculatorRemote) reference).calculate(expression);
            if (result == null) throw new IllegalStateException("EJB returned null.");
            Files.writeString(Path.of(args[1]), result, StandardCharsets.UTF_8);
        } finally {
            context.close();
        }
        // ORB helper threads must not keep the standalone client alive.
        System.exit(0);
    }
}
