package com.eventflow.service;

import com.eventflow.domain.DeliveryChannel;
import com.eventflow.domain.Message;
import com.eventflow.domain.MessageDelivery;

public interface DeliveryWorker {
    DeliveryChannel channel();
    void dispatch(Message message, MessageDelivery delivery);
}
