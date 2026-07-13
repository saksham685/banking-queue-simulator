package banking;

import java.util.PriorityQueue;
import java.util.List;
import java.util.ArrayList;
import java.util.Collections;

public class VIPQueueManager {
    private final PriorityQueue<Customer> vipQueue = new PriorityQueue<>();

    public synchronized void add(Customer customer) {
        if (customer != null && customer.getType() == CustomerType.VIP) {
            vipQueue.add(customer);
        }
    }

    public synchronized Customer poll() {
        return vipQueue.poll();
    }

    public synchronized boolean remove(Customer customer) {
        return vipQueue.remove(customer);
    }

    public synchronized boolean isEmpty() {
        return vipQueue.isEmpty();
    }

    public synchronized int size() {
        return vipQueue.size();
    }

    public synchronized List<Customer> getSortedList() {
        List<Customer> list = new ArrayList<>(vipQueue);
        Collections.sort(list);
        return list;
    }
}
