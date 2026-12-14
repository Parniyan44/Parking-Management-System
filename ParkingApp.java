package final_project;
import java.io.*;
import java.util.*;

// ===================== Enum =====================
enum VehicleType {
    CAR, MOTORCYCLE
}

// ===================== Custom exception =====================
class ParkingException extends Exception {
    public ParkingException(String message) {
        super(message);
    }
}

// ===================== Interface =====================
interface Payable {
    double calculateFee(long hours);
}

// ===================== Abstract class =====================
abstract class Vehicle implements Payable {
    private String plateNumber;
    private String ownerName;
    private VehicleType type;
    private static int totalVehicles = 0;   // static member

    public Vehicle(String plateNumber, String ownerName, VehicleType type) {
        this.plateNumber = plateNumber;
        this.ownerName = ownerName;
        this.type = type;
        totalVehicles++;
    }

    // Overloaded constructor: owner unknown
    public Vehicle(String plateNumber, VehicleType type) {
        this(plateNumber, "Unknown", type);
    }

    public String getPlateNumber() { return plateNumber; }
    public String getOwnerName()   { return ownerName; }
    public VehicleType getType()   { return type; }
    public static int getTotalVehicles() { return totalVehicles; }

    public abstract double getHourlyRate();

    // Default fee rule, can be overridden
    public double calculateFee(long hours) {
        return hours * getHourlyRate();
    }

    public String toString() {
        return type + " [" + plateNumber + ", owner: " + ownerName + "]";
    }
}

class Car extends Vehicle {
    private static final double RATE = 5.0;

    public Car(String plateNumber, String ownerName) {
        super(plateNumber, ownerName, VehicleType.CAR);
    }

    public double getHourlyRate() { return RATE; }
}

class Motorcycle extends Vehicle {
    private static final double RATE = 2.0;
    private static final double DAILY_CAP = 15.0;

    public Motorcycle(String plateNumber, String ownerName) {
        super(plateNumber, ownerName, VehicleType.MOTORCYCLE);
    }

    public double getHourlyRate() { return RATE; }

    // Overriding: a motorcycle never pays more than DAILY_CAP per 24 hours
    public double calculateFee(long hours) {
        long days = hours / 24;
        long rest = hours % 24;
        return days * DAILY_CAP + Math.min(rest * RATE, DAILY_CAP);
    }
}

// ===================== ParkingSlot =====================
class ParkingSlot {
    private int slotNumber;
    private Vehicle vehicle;   // null means free

    public ParkingSlot(int slotNumber) {
        this.slotNumber = slotNumber;
    }

    public int getSlotNumber()  { return slotNumber; }
    public Vehicle getVehicle() { return vehicle; }
    public boolean isOccupied() { return vehicle != null; }

    public void park(Vehicle v) throws ParkingException {
        if (isOccupied()) {
            throw new ParkingException("Slot " + slotNumber + " is already occupied.");
        }
        vehicle = v;
    }

    public void free() {
        vehicle = null;
    }
}

// ===================== ParkingRecord =====================
class ParkingRecord {
    private Vehicle vehicle;
    private int slotNumber;
    private long entryTime;   // milliseconds
    private long exitTime;    // 0 while still parked
    private double fee;

    public ParkingRecord(Vehicle vehicle, int slotNumber, long entryTime) {
        this.vehicle = vehicle;
        this.slotNumber = slotNumber;
        this.entryTime = entryTime;
    }

    public Vehicle getVehicle() { return vehicle; }
    public int getSlotNumber()  { return slotNumber; }
    public long getEntryTime()  { return entryTime; }
    public long getExitTime()   { return exitTime; }
    public double getFee()      { return fee; }
    public boolean isActive()   { return exitTime == 0; }

    public void complete(long exitTime, double fee) {
        this.exitTime = exitTime;
        this.fee = fee;
    }

    // plate,owner,type,slot,entry,exit,fee
    public String toCsv() {
        return vehicle.getPlateNumber() + "," + vehicle.getOwnerName() + ","
                + vehicle.getType() + "," + slotNumber + ","
                + entryTime + "," + exitTime + "," + fee;
    }

    public static ParkingRecord fromCsv(String line) {
        String[] p = line.split(",");
        Vehicle v;
        if (p[2].equals("CAR")) {
            v = new Car(p[0], p[1]);
        } else {
            v = new Motorcycle(p[0], p[1]);
        }
        ParkingRecord r = new ParkingRecord(v, Integer.parseInt(p[3]), Long.parseLong(p[4]));
        long exit = Long.parseLong(p[5]);
        if (exit != 0) {
            r.complete(exit, Double.parseDouble(p[6]));
        }
        return r;
    }
}

// ===================== ParkingSystem =====================
class ParkingSystem {
    private static final String FILE_NAME = "parking_records.txt";
    private static final long MS_PER_HOUR = 60L * 60 * 1000;

    private ArrayList<ParkingSlot> slots = new ArrayList<ParkingSlot>();
    private HashMap<String, ParkingRecord> active = new HashMap<String, ParkingRecord>();
    private ArrayList<ParkingRecord> history = new ArrayList<ParkingRecord>();

    public ParkingSystem(int totalSlots) {
        for (int i = 1; i <= totalSlots; i++) {
            slots.add(new ParkingSlot(i));
        }
        loadRecords();
    }

    // Generic method: returns the first element of a list, or null if empty
    public static <T> T findFirst(ArrayList<T> list) {
        return list.isEmpty() ? null : list.get(0);
    }

    // slotNumber 0 = assign the first free slot automatically
    public ParkingRecord parkVehicle(Vehicle v, int slotNumber) throws ParkingException {
        if (active.containsKey(v.getPlateNumber())) {
            throw new ParkingException("Vehicle " + v.getPlateNumber() + " is already parked.");
        }

        ParkingSlot slot = null;
        if (slotNumber == 0) {
            ArrayList<ParkingSlot> freeSlots = new ArrayList<ParkingSlot>();
            for (ParkingSlot s : slots) {
                if (!s.isOccupied()) freeSlots.add(s);
            }
            slot = findFirst(freeSlots);
            if (slot == null) {
                throw new ParkingException("Parking is full.");
            }
        } else {
            if (slotNumber < 1 || slotNumber > slots.size()) {
                throw new ParkingException("Slot must be between 1 and " + slots.size() + ".");
            }
            slot = slots.get(slotNumber - 1);
        }

        slot.park(v);   // throws ParkingException if occupied
        ParkingRecord record = new ParkingRecord(v, slot.getSlotNumber(), System.currentTimeMillis());
        active.put(v.getPlateNumber(), record);
        saveRecords();
        return record;
    }

    // simulatedHours <= 0 means use the real elapsed time
    public ParkingRecord exitVehicle(String plate, int simulatedHours) throws ParkingException {
        ParkingRecord record = active.get(plate);
        if (record == null) {
            throw new ParkingException("No parked vehicle with plate " + plate + ".");
        }

        long exit;
        if (simulatedHours > 0) {
            exit = record.getEntryTime() + simulatedHours * MS_PER_HOUR;
        } else {
            exit = System.currentTimeMillis();
        }

        long elapsed = exit - record.getEntryTime();
        long hours = (elapsed + MS_PER_HOUR - 1) / MS_PER_HOUR;   // round up
        if (hours < 1) hours = 1;                                  // minimum 1 hour

        Vehicle v = record.getVehicle();
        double fee = v.calculateFee(hours);   // polymorphism
        record.complete(exit, fee);

        slots.get(record.getSlotNumber() - 1).free();
        active.remove(plate);
        history.add(record);
        saveRecords();
        return record;
    }

    public void showSlots() {
        System.out.println("\n--- Parking Slots ---");
        for (ParkingSlot s : slots) {
            if (s.isOccupied()) {
                System.out.println("Slot " + s.getSlotNumber() + ": OCCUPIED by " + s.getVehicle());
            } else {
                System.out.println("Slot " + s.getSlotNumber() + ": FREE");
            }
        }
    }

    public void showActive() {
        System.out.println("\n--- Currently Parked ---");
        if (active.isEmpty()) {
            System.out.println("No vehicles are parked.");
            return;
        }
        for (ParkingRecord r : active.values()) {
            System.out.println(r.getVehicle() + " in slot " + r.getSlotNumber()
                    + ", entered at " + new Date(r.getEntryTime()));
        }
    }

    public void showHistory() {
        System.out.println("\n--- Parking History ---");
        if (history.isEmpty()) {
            System.out.println("No completed records.");
            return;
        }
        for (ParkingRecord r : history) {
            System.out.printf("%s | slot %d | %s -> %s | fee: %.2f%n",
                    r.getVehicle(), r.getSlotNumber(),
                    new Date(r.getEntryTime()), new Date(r.getExitTime()), r.getFee());
        }
    }

    // ---------- File handling ----------
    private void saveRecords() {
        BufferedWriter bw = null;
        try {
            bw = new BufferedWriter(new FileWriter(FILE_NAME));
            for (ParkingRecord r : history) {
                bw.write(r.toCsv());
                bw.newLine();
            }
            for (ParkingRecord r : active.values()) {
                bw.write(r.toCsv());
                bw.newLine();
            }
        } catch (IOException e) {
            System.out.println("Warning: could not save records: " + e.getMessage());
        } finally {
            try {
                if (bw != null) bw.close();
            } catch (IOException e) {
                System.out.println("Warning: could not close file.");
            }
        }
    }

    private void loadRecords() {
        File file = new File(FILE_NAME);
        if (!file.exists()) {
            return;
        }
        BufferedReader br = null;
        try {
            br = new BufferedReader(new FileReader(file));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                try {
                    ParkingRecord r = ParkingRecord.fromCsv(line);
                    if (r.isActive()) {
                        slots.get(r.getSlotNumber() - 1).park(r.getVehicle());
                        active.put(r.getVehicle().getPlateNumber(), r);
                    } else {
                        history.add(r);
                    }
                } catch (Exception e) {
                    System.out.println("Skipping invalid record: " + line);
                }
            }
            System.out.println("Loaded " + history.size() + " past and "
                    + active.size() + " active records.");
        } catch (IOException e) {
            System.out.println("Warning: could not read records: " + e.getMessage());
        } finally {
            try {
                if (br != null) br.close();
            } catch (IOException e) {
                System.out.println("Warning: could not close file.");
            }
        }
    }
}

// ===================== Main / Menu =====================
public class ParkingApp {
    private static Scanner sc = new Scanner(System.in);

    public static void main(String[] args) {
        ParkingSystem system = new ParkingSystem(10);
        int choice;

        do {
            System.out.println("\n===== SMART PARKING SYSTEM =====");
            System.out.println("1. Park a vehicle");
            System.out.println("2. Vehicle exit and pay fee");
            System.out.println("3. Show slot availability");
            System.out.println("4. Show currently parked vehicles");
            System.out.println("5. Show parking history");
            System.out.println("0. Quit");
            choice = readInt("Choose an option: ");

            try {
                switch (choice) {
                    case 1: handlePark(system); break;
                    case 2: handleExit(system); break;
                    case 3: system.showSlots(); break;
                    case 4: system.showActive(); break;
                    case 5: system.showHistory(); break;
                    case 0: System.out.println("Goodbye! Records are saved."); break;
                    default: System.out.println("Invalid option.");
                }
            } catch (ParkingException e) {
                System.out.println("Error: " + e.getMessage());
            }
        } while (choice != 0);
    }

    private static void handlePark(ParkingSystem system) throws ParkingException {
        System.out.print("Plate number: ");
        String plate = sc.nextLine().trim().toUpperCase();
        System.out.print("Owner name: ");
        String owner = sc.nextLine().trim().replace(",", " ");
        if (plate.isEmpty() || owner.isEmpty()) {
            throw new ParkingException("Plate and owner cannot be empty.");
        }
        int type = readInt("Vehicle type (1 = Car, 2 = Motorcycle): ");
        Vehicle v;
        if (type == 1) {
            v = new Car(plate, owner);
        } else if (type == 2) {
            v = new Motorcycle(plate, owner);
        } else {
            throw new ParkingException("Invalid vehicle type.");
        }
        int slot = readInt("Slot number (1-10, or 0 for automatic): ");
        ParkingRecord r = system.parkVehicle(v, slot);
        System.out.println("Parked " + v + " in slot " + r.getSlotNumber() + ".");
    }

    private static void handleExit(ParkingSystem system) throws ParkingException {
        System.out.print("Plate number: ");
        String plate = sc.nextLine().trim().toUpperCase();
        int hours = readInt("Hours parked (0 = use real time; for a demo try 3 or 30): ");
        ParkingRecord r = system.exitVehicle(plate, hours);
        System.out.printf("%s left slot %d. Fee to pay: %.2f%n",
                r.getVehicle(), r.getSlotNumber(), r.getFee());
    }

    private static int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Integer.parseInt(sc.nextLine().trim());
            } catch (NumberFormatException e) {
                System.out.println("Please enter a valid number.");
            }
        }
    }
}